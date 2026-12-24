using System.IO;
using AudioExtractor.Models;

namespace AudioExtractor.Services;

public static class FfmpegCommandBuilder
{
    public static string NormalizeBitrate(string? raw)
    {
        if (string.IsNullOrWhiteSpace(raw))
        {
            return "192k";
        }

        var trimmed = raw.Trim().ToLowerInvariant();
        if (trimmed.EndsWith("kbps"))
        {
            trimmed = trimmed[..^4].Trim() + "k";
        }
        else if (trimmed.EndsWith("k") || trimmed.EndsWith("m"))
        {
            // Keep as-is
        }
        else if (double.TryParse(trimmed, System.Globalization.NumberStyles.Float,
                     System.Globalization.CultureInfo.InvariantCulture, out _))
        {
            trimmed += "k";
        }

        return trimmed;
    }

    public static string ResolveExtensionForCopy(string? sourceCodecName)
    {
        var codec = (sourceCodecName ?? string.Empty).Trim().ToLowerInvariant();
        return codec switch
        {
            "aac" => ".m4a",
            "alac" => ".m4a",
            "mp3" => ".mp3",
            "opus" => ".opus",
            "vorbis" => ".ogg",
            "flac" => ".flac",
            "ac3" => ".ac3",
            "eac3" => ".eac3",
            "dts" => ".dts",
            "wmav1" or "wmav2" or "wmapro" or "wmalossless" => ".wma",
            "pcm_s16le" or "pcm_s24le" or "pcm_s32le" or "pcm_f32le" or "pcm_u8" => ".wav",
            "mp2" => ".mp2",
            _ => ".mka"
        };
    }

    public static string ResolveOutputExtension(CodecOption codec, string? sourceCodecName)
    {
        return codec.IsCopy
            ? ResolveExtensionForCopy(sourceCodecName)
            : codec.DefaultExtension;
    }

    public static string ResolveOutputPath(
        string inputPath,
        ConversionSettings settings,
        CodecOption codec,
        string? sourceCodecName,
        Func<string, bool>? fileExists = null)
    {
        fileExists ??= File.Exists;

        var inputDir = Path.GetDirectoryName(inputPath) ?? Environment.CurrentDirectory;
        var targetDir = settings.UseSameFolderAsInput || string.IsNullOrWhiteSpace(settings.OutputDirectory)
            ? inputDir
            : settings.OutputDirectory.Trim();

        var baseName = Path.GetFileNameWithoutExtension(inputPath);
        var suffix = string.IsNullOrEmpty(settings.FileNameSuffix) ? string.Empty : settings.FileNameSuffix;
        var ext = ResolveOutputExtension(codec, sourceCodecName);

        var candidate = Path.Combine(targetDir, $"{baseName}{suffix}{ext}");

        // Avoid clobbering the input file itself when converting audio -> same format in same folder
        var sameAsInput = string.Equals(
            Path.GetFullPath(candidate),
            Path.GetFullPath(inputPath),
            StringComparison.OrdinalIgnoreCase);

        if (settings.OverwriteMode == OverwriteMode.AutoRename || sameAsInput)
        {
            if (fileExists(candidate) || sameAsInput)
            {
                var counter = 1;
                string numbered;
                do
                {
                    numbered = Path.Combine(targetDir, $"{baseName}{suffix} ({counter}){ext}");
                    counter++;
                } while (fileExists(numbered) || string.Equals(
                             Path.GetFullPath(numbered),
                             Path.GetFullPath(inputPath),
                             StringComparison.OrdinalIgnoreCase));

                candidate = numbered;
            }
        }

        return candidate;
    }

    public static List<string> BuildArgumentList(
        string inputPath,
        string outputPath,
        ConversionSettings settings,
        CodecOption codec,
        int audioOrderIndex = 0,
        bool includeProgressPipe = true)
    {
        var args = new List<string>
        {
            "-hide_banner",
            "-nostdin",
            settings.OverwriteMode == OverwriteMode.Overwrite ? "-y" : "-n"
        };

        if (includeProgressPipe)
        {
            args.Add("-progress");
            args.Add("pipe:1");
            args.Add("-nostats");
        }

        args.Add("-i");
        args.Add(inputPath);

        // Extract only the selected audio stream and strip all video/subtitle/data streams
        args.Add("-map");
        args.Add($"0:a:{Math.Max(0, audioOrderIndex)}");
        args.Add("-vn");
        args.Add("-sn");
        args.Add("-dn");

        if (settings.PreserveMetadata)
        {
            args.Add("-map_metadata");
            args.Add("0");
        }
        else
        {
            args.Add("-map_metadata");
            args.Add("-1");
        }

        args.Add("-c:a");
        args.Add(codec.FfmpegCodec);

        if (!codec.IsCopy)
        {
            if (codec.SupportsBitrate)
            {
                args.Add("-b:a");
                args.Add(NormalizeBitrate(settings.Bitrate));
            }

            if (settings.SampleRate is > 0)
            {
                args.Add("-ar");
                args.Add(settings.SampleRate.Value.ToString());
            }

            if (settings.Channels is > 0)
            {
                args.Add("-ac");
                args.Add(settings.Channels.Value.ToString());
            }

            if (settings.NormalizeVolume)
            {
                args.Add("-af");
                args.Add("loudnorm");
            }
        }

        if (!string.IsNullOrWhiteSpace(settings.ExtraArguments))
        {
            args.AddRange(SplitArguments(settings.ExtraArguments));
        }

        args.Add(outputPath);
        return args;
    }

    public static string FormatCommandLineForDisplay(IEnumerable<string> args)
    {
        return "ffmpeg " + string.Join(" ", args.Select(QuoteIfNeeded));
    }

    public static string QuoteIfNeeded(string arg)
    {
        if (string.IsNullOrEmpty(arg)) return "\"\"";
        if (arg.Any(c => char.IsWhiteSpace(c) || c == '"'))
        {
            return "\"" + arg.Replace("\"", "\\\"") + "\"";
        }
        return arg;
    }

    public static IEnumerable<string> SplitArguments(string raw)
    {
        var list = new List<string>();
        var current = new System.Text.StringBuilder();
        var inQuotes = false;

        for (var i = 0; i < raw.Length; i++)
        {
            var c = raw[i];
            if (c == '"')
            {
                inQuotes = !inQuotes;
            }
            else if (char.IsWhiteSpace(c) && !inQuotes)
            {
                if (current.Length > 0)
                {
                    list.Add(current.ToString());
                    current.Clear();
                }
            }
            else
            {
                current.Append(c);
            }
        }

        if (current.Length > 0)
        {
            list.Add(current.ToString());
        }

        return list;
    }
}
