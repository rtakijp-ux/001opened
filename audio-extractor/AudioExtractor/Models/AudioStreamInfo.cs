namespace AudioExtractor.Models;

public sealed class AudioStreamInfo
{
    public int StreamIndex { get; set; }
    public int AudioOrderIndex { get; set; }
    public string CodecName { get; set; } = string.Empty;
    public int? SampleRate { get; set; }
    public int? Channels { get; set; }
    public long? BitRateBps { get; set; }
    public string Language { get; set; } = string.Empty;
    public string Title { get; set; } = string.Empty;

    public string DisplayText
    {
        get
        {
            var parts = new List<string> { $"#{AudioOrderIndex + 1} ({CodecName.ToUpperInvariant()})" };
            if (BitRateBps is > 0)
            {
                parts.Add($"{BitRateBps.Value / 1000} kbps");
            }
            if (SampleRate is > 0)
            {
                parts.Add($"{SampleRate.Value / 1000.0:0.#} kHz");
            }
            if (Channels is > 0)
            {
                parts.Add(Channels.Value switch
                {
                    1 => "モノラル",
                    2 => "ステレオ",
                    _ => $"{Channels.Value}ch"
                });
            }
            if (!string.IsNullOrWhiteSpace(Language))
            {
                parts.Add(Language);
            }
            if (!string.IsNullOrWhiteSpace(Title))
            {
                parts.Add(Title);
            }
            return string.Join(" / ", parts);
        }
    }
}
