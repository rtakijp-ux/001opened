namespace AudioExtractor.Models;

public enum OverwriteMode
{
    AutoRename,
    Overwrite,
    Skip
}

public sealed class ConversionSettings
{
    public string CodecId { get; set; } = "mp3";
    public string Bitrate { get; set; } = "192k";
    public int? SampleRate { get; set; } = null; // null = keep original
    public int? Channels { get; set; } = null;   // null = keep original
    public bool NormalizeVolume { get; set; } = false;
    public bool PreserveMetadata { get; set; } = true;
    public bool UseSameFolderAsInput { get; set; } = true;
    public string OutputDirectory { get; set; } = string.Empty;
    public OverwriteMode OverwriteMode { get; set; } = OverwriteMode.AutoRename;
    public string FileNameSuffix { get; set; } = string.Empty;
    public string ExtraArguments { get; set; } = string.Empty;
}
