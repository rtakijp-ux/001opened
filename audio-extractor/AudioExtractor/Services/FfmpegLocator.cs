using System.IO;

namespace AudioExtractor.Services;

public static class FfmpegLocator
{
    public sealed record FfmpegPaths(string? FfmpegPath, string? FfprobePath)
    {
        public bool IsAvailable => !string.IsNullOrEmpty(FfmpegPath) && File.Exists(FfmpegPath);
    }

    public static FfmpegPaths Locate()
    {
        return new FfmpegPaths(FindExecutable("ffmpeg.exe"), FindExecutable("ffprobe.exe"));
    }

    private static string? FindExecutable(string exeName)
    {
        var baseDir = AppContext.BaseDirectory;
        var candidates = new[]
        {
            Path.Combine(baseDir, exeName),
            Path.Combine(baseDir, "ffmpeg", exeName),
            Path.Combine(baseDir, "tools", exeName),
            Path.Combine(baseDir, "bin", exeName)
        };

        foreach (var candidate in candidates)
        {
            if (File.Exists(candidate))
            {
                return candidate;
            }
        }

        // Fallback to PATH if available (read-only lookup, never modifies PATH)
        var pathEnv = Environment.GetEnvironmentVariable("PATH");
        if (!string.IsNullOrWhiteSpace(pathEnv))
        {
            foreach (var dir in pathEnv.Split(Path.PathSeparator, StringSplitOptions.RemoveEmptyEntries))
            {
                try
                {
                    var fullPath = Path.Combine(dir.Trim(), exeName);
                    if (File.Exists(fullPath))
                    {
                        return fullPath;
                    }
                }
                catch
                {
                    // Ignore malformed PATH entries
                }
            }
        }

        return null;
    }
}
