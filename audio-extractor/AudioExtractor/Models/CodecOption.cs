namespace AudioExtractor.Models;

public sealed class CodecOption
{
    public required string Id { get; init; }
    public required string DisplayName { get; init; }
    public required string FfmpegCodec { get; init; }
    public required string DefaultExtension { get; init; }
    public bool SupportsBitrate { get; init; }
    public string Description { get; init; } = string.Empty;
    public bool IsCopy => Id == "copy";

    public override string ToString() => DisplayName;

    public static IReadOnlyList<CodecOption> All { get; } =
    [
        new()
        {
            Id = "copy",
            DisplayName = "無劣化コピー（元データのまま抽出）",
            FfmpegCodec = "copy",
            DefaultExtension = "",
            SupportsBitrate = false,
            Description = "再エンコードせず最高速・無劣化で音声トラックを取り出します。"
        },
        new()
        {
            Id = "mp3",
            DisplayName = "MP3 (libmp3lame)",
            FfmpegCodec = "libmp3lame",
            DefaultExtension = ".mp3",
            SupportsBitrate = true,
            Description = "最も互換性が高い圧縮音声形式。"
        },
        new()
        {
            Id = "aac",
            DisplayName = "AAC (.m4a)",
            FfmpegCodec = "aac",
            DefaultExtension = ".m4a",
            SupportsBitrate = true,
            Description = "高音質・高効率。スマホやPCで広く対応。"
        },
        new()
        {
            Id = "flac",
            DisplayName = "FLAC（可逆圧縮）",
            FfmpegCodec = "flac",
            DefaultExtension = ".flac",
            SupportsBitrate = false,
            Description = "音質劣化なしでファイルサイズを圧縮。"
        },
        new()
        {
            Id = "wav16",
            DisplayName = "WAV (PCM 16-bit / 非圧縮)",
            FfmpegCodec = "pcm_s16le",
            DefaultExtension = ".wav",
            SupportsBitrate = false,
            Description = "編集用途に最適な標準非圧縮形式。"
        },
        new()
        {
            Id = "wav24",
            DisplayName = "WAV (PCM 24-bit / 非圧縮)",
            FfmpegCodec = "pcm_s24le",
            DefaultExtension = ".wav",
            SupportsBitrate = false,
            Description = "高解像度な非圧縮形式。"
        },
        new()
        {
            Id = "opus",
            DisplayName = "Opus (.opus)",
            FfmpegCodec = "libopus",
            DefaultExtension = ".opus",
            SupportsBitrate = true,
            Description = "低ビットレートでも非常に高音質な最新コーデック。"
        },
        new()
        {
            Id = "vorbis",
            DisplayName = "OGG Vorbis (.ogg)",
            FfmpegCodec = "libvorbis",
            DefaultExtension = ".ogg",
            SupportsBitrate = true,
            Description = "オープンな圧縮音声形式。"
        },
        new()
        {
            Id = "alac",
            DisplayName = "ALAC (Apple Lossless / .m4a)",
            FfmpegCodec = "alac",
            DefaultExtension = ".m4a",
            SupportsBitrate = false,
            Description = "Apple機器と互換性の高い可逆圧縮形式。"
        },
        new()
        {
            Id = "ac3",
            DisplayName = "AC-3 (Dolby Digital / .ac3)",
            FfmpegCodec = "ac3",
            DefaultExtension = ".ac3",
            SupportsBitrate = true,
            Description = "映像機器で広く利用される圧縮音声形式。"
        },
        new()
        {
            Id = "wma",
            DisplayName = "WMA v2 (.wma)",
            FfmpegCodec = "wmav2",
            DefaultExtension = ".wma",
            SupportsBitrate = true,
            Description = "Windows標準の従来形式。"
        }
    ];

    public static CodecOption FindById(string? id)
    {
        return All.FirstOrDefault(c => string.Equals(c.Id, id, StringComparison.OrdinalIgnoreCase)) ?? All[1]; // default MP3
    }
}
