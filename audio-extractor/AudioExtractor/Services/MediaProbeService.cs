using System.Diagnostics;
using System.Globalization;
using System.Text.Json;
using AudioExtractor.Models;

namespace AudioExtractor.Services;

public static class MediaProbeService
{
    public static async Task ProbeAsync(MediaItem item, string? ffprobePath, CancellationToken cancellationToken = default)
    {
        if (string.IsNullOrWhiteSpace(ffprobePath))
        {
            item.Summary = "ffprobe未検出（変換は実行可能）";
            return;
        }

        var psi = new ProcessStartInfo
        {
            FileName = ffprobePath,
            UseShellExecute = false,
            CreateNoWindow = true,
            RedirectStandardOutput = true,
            RedirectStandardError = true,
            StandardOutputEncoding = System.Text.Encoding.UTF8,
            StandardErrorEncoding = System.Text.Encoding.UTF8
        };

        psi.ArgumentList.Add("-v");
        psi.ArgumentList.Add("quiet");
        psi.ArgumentList.Add("-print_format");
        psi.ArgumentList.Add("json");
        psi.ArgumentList.Add("-show_format");
        psi.ArgumentList.Add("-show_streams");
        psi.ArgumentList.Add("-select_streams");
        psi.ArgumentList.Add("a");
        psi.ArgumentList.Add(item.InputPath);

        try
        {
            using var process = Process.Start(psi);
            if (process is null)
            {
                item.Summary = "解析失敗";
                return;
            }

            var output = await process.StandardOutput.ReadToEndAsync(cancellationToken);
            await process.WaitForExitAsync(cancellationToken);

            if (process.ExitCode != 0 || string.IsNullOrWhiteSpace(output))
            {
                item.Summary = "情報取得失敗";
                return;
            }

            using var doc = JsonDocument.Parse(output);
            var root = doc.RootElement;

            if (root.TryGetProperty("format", out var formatEl) &&
                formatEl.TryGetProperty("duration", out var durEl) &&
                double.TryParse(durEl.GetString(), NumberStyles.Float, CultureInfo.InvariantCulture, out var seconds) &&
                seconds > 0)
            {
                item.Duration = TimeSpan.FromSeconds(seconds);
            }

            var streams = new List<AudioStreamInfo>();
            if (root.TryGetProperty("streams", out var streamsEl) && streamsEl.ValueKind == JsonValueKind.Array)
            {
                var order = 0;
                foreach (var s in streamsEl.EnumerateArray())
                {
                    var info = new AudioStreamInfo
                    {
                        AudioOrderIndex = order++,
                        StreamIndex = s.TryGetProperty("index", out var idx) && idx.TryGetInt32(out var iv) ? iv : order - 1,
                        CodecName = s.TryGetProperty("codec_name", out var cn) ? cn.GetString() ?? string.Empty : string.Empty
                    };

                    if (s.TryGetProperty("sample_rate", out var sr) &&
                        int.TryParse(sr.GetString(), NumberStyles.Integer, CultureInfo.InvariantCulture, out var srVal))
                    {
                        info.SampleRate = srVal;
                    }

                    if (s.TryGetProperty("channels", out var ch) && ch.TryGetInt32(out var chVal))
                    {
                        info.Channels = chVal;
                    }

                    if (s.TryGetProperty("bit_rate", out var br) &&
                        long.TryParse(br.GetString(), NumberStyles.Integer, CultureInfo.InvariantCulture, out var brVal))
                    {
                        info.BitRateBps = brVal;
                    }

                    if (s.TryGetProperty("tags", out var tags) && tags.ValueKind == JsonValueKind.Object)
                    {
                        if (tags.TryGetProperty("language", out var lang))
                            info.Language = lang.GetString() ?? string.Empty;
                        if (tags.TryGetProperty("title", out var title))
                            info.Title = title.GetString() ?? string.Empty;
                    }

                    streams.Add(info);
                }
            }

            item.AudioStreams = streams;
            item.SelectedAudioOrderIndex = 0;
            item.UpdateSummary();
        }
        catch (OperationCanceledException)
        {
            // Ignored
        }
        catch
        {
            item.Summary = "解析エラー";
        }
    }
}
