using AudioExtractor.Models;
using AudioExtractor.Services;
using Xunit;

namespace AudioExtractor.Tests;

public class FfmpegCommandBuilderTests
{
    [Theory]
    [InlineData("192", "192k")]
    [InlineData("192k", "192k")]
    [InlineData("192 kbps", "192k")]
    [InlineData("320KBPS", "320k")]
    [InlineData("1.5m", "1.5m")]
    [InlineData("", "192k")]
    [InlineData(null, "192k")]
    public void NormalizeBitrate_HandlesVariousInputs(string? input, string expected)
    {
        Assert.Equal(expected, FfmpegCommandBuilder.NormalizeBitrate(input));
    }

    [Theory]
    [InlineData("aac", ".m4a")]
    [InlineData("mp3", ".mp3")]
    [InlineData("opus", ".opus")]
    [InlineData("vorbis", ".ogg")]
    [InlineData("flac", ".flac")]
    [InlineData("pcm_s16le", ".wav")]
    [InlineData("unknown_codec", ".mka")]
    public void ResolveExtensionForCopy_MapsKnownCodecs(string sourceCodec, string expectedExt)
    {
        Assert.Equal(expectedExt, FfmpegCommandBuilder.ResolveExtensionForCopy(sourceCodec));
    }

    [Fact]
    public void ResolveOutputPath_AutoRenamesWhenFileExists()
    {
        var input = Path.Combine(Path.GetTempPath(), "movie.mp4");
        var settings = new ConversionSettings
        {
            CodecId = "mp3",
            UseSameFolderAsInput = true,
            OverwriteMode = OverwriteMode.AutoRename,
            FileNameSuffix = "_audio"
        };
        var codec = CodecOption.FindById("mp3");
        var existing = new HashSet<string>(StringComparer.OrdinalIgnoreCase)
        {
            Path.Combine(Path.GetTempPath(), "movie_audio.mp3"),
            Path.Combine(Path.GetTempPath(), "movie_audio (1).mp3")
        };

        var result = FfmpegCommandBuilder.ResolveOutputPath(
            input, settings, codec, "aac", fileExists: p => existing.Contains(p));

        Assert.EndsWith("movie_audio (2).mp3", result);
    }

    [Fact]
    public void BuildArgumentList_IncludesCodecBitrateSampleRateChannelsAndLoudnorm()
    {
        var settings = new ConversionSettings
        {
            CodecId = "mp3",
            Bitrate = "256",
            SampleRate = 48000,
            Channels = 2,
            NormalizeVolume = true,
            PreserveMetadata = true,
            OverwriteMode = OverwriteMode.Overwrite,
            ExtraArguments = "-q:a 2"
        };
        var codec = CodecOption.FindById("mp3");

        var args = FfmpegCommandBuilder.BuildArgumentList("in.mp4", "out.mp3", settings, codec, audioOrderIndex: 1);

        Assert.Contains("-y", args);
        Assert.Contains("-vn", args);
        Assert.Contains("0:a:1", args);
        Assert.Contains("libmp3lame", args);
        Assert.Contains("256k", args);
        Assert.Contains("48000", args);
        Assert.Contains("2", args);
        Assert.Contains("loudnorm", args);
        Assert.Contains("-q:a", args);
        Assert.Equal("out.mp3", args[^1]);
    }

    [Fact]
    public void BuildArgumentList_CopyModeOmitsReencodingOptions()
    {
        var settings = new ConversionSettings
        {
            CodecId = "copy",
            Bitrate = "320k",
            SampleRate = 44100,
            Channels = 1,
            NormalizeVolume = true,
            PreserveMetadata = false
        };
        var codec = CodecOption.FindById("copy");

        var args = FfmpegCommandBuilder.BuildArgumentList("in.mp4", "out.m4a", settings, codec);

        Assert.Contains("copy", args);
        Assert.DoesNotContain("-b:a", args);
        Assert.DoesNotContain("-ar", args);
        Assert.DoesNotContain("-ac", args);
        Assert.DoesNotContain("loudnorm", args);
        Assert.Contains("-1", args);
    }
}
