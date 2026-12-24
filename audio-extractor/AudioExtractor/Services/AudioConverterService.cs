using System.Diagnostics;
using System.IO;
using System.Text;
using AudioExtractor.Models;

namespace AudioExtractor.Services;

public static class AudioConverterService
{
    public sealed record ConversionResult(bool Success, bool Skipped, string OutputPath, string ErrorMessage);

    public static async Task<ConversionResult> ConvertAsync(
        MediaItem item,
        ConversionSettings settings,
        string ffmpegPath,
        Action<double>? onProgress,
        Action<string>? onLog,
        CancellationToken cancellationToken)
    {
        var codec = CodecOption.FindById(settings.CodecId);
        var sourceCodec = item.SelectedAudioStream?.CodecName;
        var outputPath = FfmpegCommandBuilder.ResolveOutputPath(item.InputPath, settings, codec, sourceCodec);

        if (settings.OverwriteMode == OverwriteMode.Skip && File.Exists(outputPath))
        {
            onLog?.Invoke($"[スキップ] 既存ファイルあり: {outputPath}");
            return new ConversionResult(true, true, outputPath, string.Empty);
        }

        var outputDir = Path.GetDirectoryName(outputPath);
        if (!string.IsNullOrEmpty(outputDir) && !Directory.Exists(outputDir))
        {
            Directory.CreateDirectory(outputDir);
        }

        var args = FfmpegCommandBuilder.BuildArgumentList(
            item.InputPath,
            outputPath,
            settings,
            codec,
            item.SelectedAudioOrderIndex,
            includeProgressPipe: true);

        onLog?.Invoke($"> {FfmpegCommandBuilder.FormatCommandLineForDisplay(args)}");

        var psi = new ProcessStartInfo
        {
            FileName = ffmpegPath,
            UseShellExecute = false,
            CreateNoWindow = true,
            RedirectStandardOutput = true,
            RedirectStandardError = true,
            StandardOutputEncoding = Encoding.UTF8,
            StandardErrorEncoding = Encoding.UTF8
        };

        foreach (var arg in args)
        {
            psi.ArgumentList.Add(arg);
        }

        using var process = Process.Start(psi);
        if (process is null)
        {
            return new ConversionResult(false, false, outputPath, "ffmpeg プロセスの起動に失敗しました。");
        }

        var stderrBuilder = new StringBuilder();
        var stderrTask = Task.Run(async () =>
        {
            string? line;
            while ((line = await process.StandardError.ReadLineAsync(cancellationToken).ConfigureAwait(false)) != null)
            {
                stderrBuilder.AppendLine(line);
                onLog?.Invoke(line);
            }
        }, cancellationToken);

        var totalDurationUs = item.Duration.HasValue && item.Duration.Value > TimeSpan.Zero
            ? item.Duration.Value.TotalMilliseconds * 1000.0
            : 0.0;

        try
        {
            var stdoutTask = Task.Run(async () =>
            {
                string? line;
                while ((line = await process.StandardOutput.ReadLineAsync(cancellationToken).ConfigureAwait(false)) != null)
                {
                    if (totalDurationUs > 0 && line.StartsWith("out_time_us=", StringComparison.Ordinal))
                    {
                        var valStr = line["out_time_us=".Length..].Trim();
                        if (long.TryParse(valStr, out var outUs) && outUs >= 0)
                        {
                            var pct = Math.Clamp(outUs / totalDurationUs * 100.0, 0.0, 99.9);
                            onProgress?.Invoke(pct);
                        }
                    }
                    else if (line == "progress=end")
                    {
                        onProgress?.Invoke(100.0);
                    }
                }
            }, cancellationToken);

            await process.WaitForExitAsync(cancellationToken).ConfigureAwait(false);
            await Task.WhenAll(stdoutTask, stderrTask).ConfigureAwait(false);
        }
        catch (OperationCanceledException)
        {
            try
            {
                if (!process.HasExited)
                {
                    process.Kill(entireProcessTree: true);
                }
            }
            catch
            {
                // Ignore kill errors
            }

            // Remove partially written output file on cancel
            try
            {
                if (File.Exists(outputPath))
                {
                    File.Delete(outputPath);
                }
            }
            catch
            {
                // Ignore cleanup errors
            }

            throw;
        }

        if (process.ExitCode != 0)
        {
            return new ConversionResult(false, false, outputPath, stderrBuilder.ToString().Trim());
        }

        onProgress?.Invoke(100.0);
        return new ConversionResult(true, false, outputPath, string.Empty);
    }
}
