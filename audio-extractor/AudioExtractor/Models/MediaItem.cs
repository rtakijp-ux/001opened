using System.ComponentModel;
using System.IO;
using System.Runtime.CompilerServices;

namespace AudioExtractor.Models;

public sealed class MediaItem : INotifyPropertyChanged
{
    private string _status = "待機中";
    private double _progress;
    private string _outputPath = string.Empty;
    private int _selectedAudioOrderIndex;
    private string _summary = "解析中...";

    public MediaItem(string inputPath)
    {
        InputPath = inputPath;
        FileName = Path.GetFileName(inputPath);
    }

    public string InputPath { get; }
    public string FileName { get; }
    public TimeSpan? Duration { get; set; }
    public List<AudioStreamInfo> AudioStreams { get; set; } = [];

    public int SelectedAudioOrderIndex
    {
        get => _selectedAudioOrderIndex;
        set
        {
            if (_selectedAudioOrderIndex != value)
            {
                _selectedAudioOrderIndex = value;
                OnPropertyChanged();
            }
        }
    }

    public AudioStreamInfo? SelectedAudioStream =>
        AudioStreams.FirstOrDefault(s => s.AudioOrderIndex == SelectedAudioOrderIndex)
        ?? AudioStreams.FirstOrDefault();

    public string Summary
    {
        get => _summary;
        set
        {
            if (_summary != value)
            {
                _summary = value;
                OnPropertyChanged();
            }
        }
    }

    public string Status
    {
        get => _status;
        set
        {
            if (_status != value)
            {
                _status = value;
                OnPropertyChanged();
            }
        }
    }

    public double Progress
    {
        get => _progress;
        set
        {
            if (Math.Abs(_progress - value) > 0.01)
            {
                _progress = value;
                OnPropertyChanged();
            }
        }
    }

    public string OutputPath
    {
        get => _outputPath;
        set
        {
            if (_outputPath != value)
            {
                _outputPath = value;
                OnPropertyChanged();
            }
        }
    }

    public void UpdateSummary()
    {
        if (AudioStreams.Count == 0)
        {
            Summary = "音声トラックなし";
            return;
        }

        var parts = new List<string>();
        if (Duration.HasValue && Duration.Value > TimeSpan.Zero)
        {
            parts.Add(Duration.Value.TotalHours >= 1
                ? Duration.Value.ToString(@"h\:mm\:ss")
                : Duration.Value.ToString(@"mm\:ss"));
        }

        var stream = SelectedAudioStream;
        if (stream != null)
        {
            parts.Add(stream.CodecName.ToUpperInvariant());
            if (stream.BitRateBps is > 0) parts.Add($"{stream.BitRateBps.Value / 1000}kbps");
            if (stream.SampleRate is > 0) parts.Add($"{stream.SampleRate.Value / 1000.0:0.#}kHz");
        }

        if (AudioStreams.Count > 1)
        {
            parts.Add($"全{AudioStreams.Count}トラック");
        }

        Summary = string.Join(" / ", parts);
    }

    public event PropertyChangedEventHandler? PropertyChanged;

    private void OnPropertyChanged([CallerMemberName] string? propertyName = null)
        => PropertyChanged?.Invoke(this, new PropertyChangedEventArgs(propertyName));
}
