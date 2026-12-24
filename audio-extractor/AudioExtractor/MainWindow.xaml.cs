using System.Collections.ObjectModel;
using System.Collections.Specialized;
using System.Diagnostics;
using System.IO;
using System.Windows;
using System.Windows.Controls;
using System.Windows.Media;
using AudioExtractor.Models;
using AudioExtractor.Services;
using Microsoft.Win32;

namespace AudioExtractor;

public partial class MainWindow : Window
{
    private static readonly HashSet<string> SupportedExtensions = new(StringComparer.OrdinalIgnoreCase)
    {
        ".mp4", ".m4v", ".mkv", ".mov", ".avi", ".wmv", ".flv", ".webm",
        ".ts", ".m2ts", ".mts", ".mpg", ".mpeg", ".3gp", ".3g2", ".ogv",
        ".asf", ".vob", ".divx", ".rmvb",
        // Audio inputs are also supported for format conversion
        ".mp3", ".m4a", ".aac", ".flac", ".wav", ".ogg", ".opus", ".wma", ".ac3"
    };

    private readonly ObservableCollection<MediaItem> _items = [];
    private FfmpegLocator.FfmpegPaths _ffmpegPaths = new(null, null);
    private CancellationTokenSource? _cts;
    private string? _lastOutputFolder;
    private bool _isInitializing = true;

    public MainWindow()
    {
        InitializeComponent();

        FileGrid.ItemsSource = _items;
        _items.CollectionChanged += Items_CollectionChanged;

        CodecComboBox.ItemsSource = CodecOption.All;
        LoadSettings();
        DetectFfmpeg();
        UpdateUiForCodec();
        UpdateEmptyState();

        _isInitializing = false;
        Closing += (_, _) => SaveSettings();
    }

    private void DetectFfmpeg()
    {
        _ffmpegPaths = FfmpegLocator.Locate();
        if (_ffmpegPaths.IsAvailable)
        {
            FfmpegStatusBadge.Background = new SolidColorBrush(Color.FromRgb(220, 252, 231));
            FfmpegStatusBadge.BorderBrush = new SolidColorBrush(Color.FromRgb(134, 239, 172));
            FfmpegStatusText.Foreground = new SolidColorBrush(Color.FromRgb(22, 101, 52));
            FfmpegStatusText.Text = _ffmpegPaths.FfprobePath != null
                ? "FFmpeg / FFprobe 準備完了"
                : "FFmpeg 準備完了（ffprobeなし）";
            AppendLog($"FFmpeg検出: {_ffmpegPaths.FfmpegPath}");
            if (_ffmpegPaths.FfprobePath != null)
            {
                AppendLog($"FFprobe検出: {_ffmpegPaths.FfprobePath}");
            }
        }
        else
        {
            FfmpegStatusBadge.Background = new SolidColorBrush(Color.FromRgb(254, 226, 226));
            FfmpegStatusBadge.BorderBrush = new SolidColorBrush(Color.FromRgb(252, 165, 165));
            FfmpegStatusText.Foreground = new SolidColorBrush(Color.FromRgb(153, 27, 27));
            FfmpegStatusText.Text = "FFmpeg 未検出";
            AppendLog("警告: ffmpeg.exe が見つかりません。AudioExtractor.exe と同じフォルダに ffmpeg.exe を配置してください。");
        }
    }

    private void LoadSettings()
    {
        var s = SettingsStore.Load();

        CodecComboBox.SelectedItem = CodecOption.FindById(s.CodecId);
        BitrateComboBox.Text = string.IsNullOrWhiteSpace(s.Bitrate) ? "192k" : s.Bitrate;

        SelectComboItemByTag(SampleRateComboBox, s.SampleRate?.ToString() ?? string.Empty);
        SelectComboItemByTag(ChannelsComboBox, s.Channels?.ToString() ?? string.Empty);
        SelectComboItemByTag(OverwriteModeComboBox, s.OverwriteMode.ToString());

        SameFolderCheckBox.IsChecked = s.UseSameFolderAsInput;
        OutputDirTextBox.Text = s.OutputDirectory;
        OutputDirTextBox.IsEnabled = !s.UseSameFolderAsInput;
        BrowseOutputButton.IsEnabled = !s.UseSameFolderAsInput;

        PreserveMetadataCheckBox.IsChecked = s.PreserveMetadata;
        NormalizeVolumeCheckBox.IsChecked = s.NormalizeVolume;
        SuffixTextBox.Text = s.FileNameSuffix;
        ExtraArgsTextBox.Text = s.ExtraArguments;
    }

    private ConversionSettings ReadCurrentSettings()
    {
        var codec = CodecComboBox.SelectedItem as CodecOption ?? CodecOption.All[1];

        int? sampleRate = null;
        if (SampleRateComboBox.SelectedItem is ComboBoxItem srItem &&
            int.TryParse(srItem.Tag?.ToString(), out var srVal))
        {
            sampleRate = srVal;
        }

        int? channels = null;
        if (ChannelsComboBox.SelectedItem is ComboBoxItem chItem &&
            int.TryParse(chItem.Tag?.ToString(), out var chVal))
        {
            channels = chVal;
        }

        var overwriteMode = OverwriteMode.AutoRename;
        if (OverwriteModeComboBox.SelectedItem is ComboBoxItem owItem &&
            Enum.TryParse<OverwriteMode>(owItem.Tag?.ToString(), out var parsedMode))
        {
            overwriteMode = parsedMode;
        }

        return new ConversionSettings
        {
            CodecId = codec.Id,
            Bitrate = BitrateComboBox.Text.Trim(),
            SampleRate = sampleRate,
            Channels = channels,
            UseSameFolderAsInput = SameFolderCheckBox.IsChecked == true,
            OutputDirectory = OutputDirTextBox.Text.Trim(),
            OverwriteMode = overwriteMode,
            PreserveMetadata = PreserveMetadataCheckBox.IsChecked == true,
            NormalizeVolume = NormalizeVolumeCheckBox.IsChecked == true,
            FileNameSuffix = SuffixTextBox.Text,
            ExtraArguments = ExtraArgsTextBox.Text.Trim()
        };
    }

    private void SaveSettings()
    {
        SettingsStore.Save(ReadCurrentSettings());
    }

    private static void SelectComboItemByTag(ComboBox combo, string tag)
    {
        foreach (var obj in combo.Items)
        {
            if (obj is ComboBoxItem item && string.Equals(item.Tag?.ToString() ?? string.Empty, tag, StringComparison.OrdinalIgnoreCase))
            {
                combo.SelectedItem = item;
                return;
            }
        }
        if (combo.Items.Count > 0)
        {
            combo.SelectedIndex = 0;
        }
    }

    private void Items_CollectionChanged(object? sender, NotifyCollectionChangedEventArgs e)
    {
        UpdateEmptyState();
    }

    private void UpdateEmptyState()
    {
        FileCountText.Text = $"（{_items.Count}件）";
        EmptyHintOverlay.Visibility = _items.Count == 0 ? Visibility.Visible : Visibility.Collapsed;
    }

    private void UpdateUiForCodec()
    {
        if (CodecComboBox.SelectedItem is not CodecOption codec)
        {
            return;
        }

        CodecDescriptionText.Text = codec.Description;
        BitrateComboBox.IsEnabled = codec.SupportsBitrate;
        SampleRateComboBox.IsEnabled = !codec.IsCopy;
        ChannelsComboBox.IsEnabled = !codec.IsCopy;
        NormalizeVolumeCheckBox.IsEnabled = !codec.IsCopy;
    }

    private async Task AddPathsAsync(IEnumerable<string> paths)
    {
        var added = new List<MediaItem>();

        foreach (var rawPath in paths)
        {
            if (File.Exists(rawPath))
            {
                TryAddFile(rawPath, added);
            }
            else if (Directory.Exists(rawPath))
            {
                try
                {
                    foreach (var file in Directory.EnumerateFiles(rawPath, "*.*", SearchOption.AllDirectories))
                    {
                        if (SupportedExtensions.Contains(Path.GetExtension(file)))
                        {
                            TryAddFile(file, added);
                        }
                    }
                }
                catch (Exception ex)
                {
                    AppendLog($"フォルダ走査エラー ({rawPath}): {ex.Message}");
                }
            }
        }

        if (added.Count == 0) return;

        // Probe added files in background
        foreach (var item in added)
        {
            await MediaProbeService.ProbeAsync(item, _ffmpegPaths.FfprobePath);
        }

        if (FileGrid.SelectedItem is MediaItem selected)
        {
            UpdateTrackSelector(selected);
        }
    }

    private void TryAddFile(string path, List<MediaItem> added)
    {
        var fullPath = Path.GetFullPath(path);
        if (_items.Any(i => string.Equals(i.InputPath, fullPath, StringComparison.OrdinalIgnoreCase)))
        {
            return;
        }

        var item = new MediaItem(fullPath);
        _items.Add(item);
        added.Add(item);
    }

    private void UpdateTrackSelector(MediaItem? item)
    {
        if (item == null || item.AudioStreams.Count <= 1)
        {
            TrackSelectorPanel.Visibility = Visibility.Collapsed;
            TrackComboBox.ItemsSource = null;
            return;
        }

        TrackSelectorPanel.Visibility = Visibility.Visible;
        TrackComboBox.ItemsSource = item.AudioStreams.Select(s => s.DisplayText).ToList();
        TrackComboBox.SelectedIndex = Math.Clamp(item.SelectedAudioOrderIndex, 0, item.AudioStreams.Count - 1);
    }

    private void AppendLog(string message)
    {
        if (!Dispatcher.CheckAccess())
        {
            Dispatcher.Invoke(() => AppendLog(message));
            return;
        }

        LogTextBox.AppendText(message + Environment.NewLine);
        LogTextBox.ScrollToEnd();
    }

    private void SetBusy(bool busy)
    {
        StartButton.IsEnabled = !busy;
        CancelButton.IsEnabled = busy;
        AddFilesButton.IsEnabled = !busy;
        AddFolderButton.IsEnabled = !busy;
        RemoveSelectedButton.IsEnabled = !busy;
        ClearFilesButton.IsEnabled = !busy;
    }

    // --- Event Handlers ---

    private void Window_DragOver(object sender, DragEventArgs e)
    {
        if (_cts == null && e.Data.GetDataPresent(DataFormats.FileDrop))
        {
            e.Effects = DragDropEffects.Copy;
        }
        else
        {
            e.Effects = DragDropEffects.None;
        }
        e.Handled = true;
    }

    private async void Window_Drop(object sender, DragEventArgs e)
    {
        if (_cts != null) return;
        if (e.Data.GetData(DataFormats.FileDrop) is string[] files && files.Length > 0)
        {
            await AddPathsAsync(files);
        }
    }

    private async void AddFilesButton_Click(object sender, RoutedEventArgs e)
    {
        var dialog = new OpenFileDialog
        {
            Title = "動画・音声ファイルを選択",
            Multiselect = true,
            Filter = "動画・音声ファイル|*.mp4;*.m4v;*.mkv;*.mov;*.avi;*.wmv;*.flv;*.webm;*.ts;*.m2ts;*.mts;*.mpg;*.mpeg;*.3gp;*.mp3;*.m4a;*.aac;*.flac;*.wav;*.ogg;*.opus;*.wma;*.ac3|すべてのファイル|*.*"
        };

        if (dialog.ShowDialog(this) == true)
        {
            await AddPathsAsync(dialog.FileNames);
        }
    }

    private async void AddFolderButton_Click(object sender, RoutedEventArgs e)
    {
        var dialog = new OpenFolderDialog
        {
            Title = "動画ファイルを含むフォルダを選択"
        };

        if (dialog.ShowDialog(this) == true)
        {
            await AddPathsAsync([dialog.FolderName]);
        }
    }

    private void RemoveSelectedButton_Click(object sender, RoutedEventArgs e)
    {
        var selected = FileGrid.SelectedItems.OfType<MediaItem>().ToList();
        foreach (var item in selected)
        {
            _items.Remove(item);
        }
        UpdateTrackSelector(null);
    }

    private void ClearFilesButton_Click(object sender, RoutedEventArgs e)
    {
        _items.Clear();
        OverallProgressBar.Value = 0;
        OverallStatusText.Text = "ファイルを追加して「抽出・変換を開始」をクリックしてください。";
        UpdateTrackSelector(null);
    }

    private void FileGrid_SelectionChanged(object sender, SelectionChangedEventArgs e)
    {
        UpdateTrackSelector(FileGrid.SelectedItem as MediaItem);
    }

    private void TrackComboBox_SelectionChanged(object sender, SelectionChangedEventArgs e)
    {
        if (FileGrid.SelectedItem is MediaItem item && TrackComboBox.SelectedIndex >= 0)
        {
            item.SelectedAudioOrderIndex = TrackComboBox.SelectedIndex;
            item.UpdateSummary();
        }
    }

    private void CodecComboBox_SelectionChanged(object sender, SelectionChangedEventArgs e)
    {
        if (!_isInitializing)
        {
            UpdateUiForCodec();
        }
    }

    private void SameFolderCheckBox_Changed(object sender, RoutedEventArgs e)
    {
        var same = SameFolderCheckBox.IsChecked == true;
        OutputDirTextBox.IsEnabled = !same;
        BrowseOutputButton.IsEnabled = !same;
    }

    private void BrowseOutputButton_Click(object sender, RoutedEventArgs e)
    {
        var dialog = new OpenFolderDialog
        {
            Title = "音声ファイルの保存先フォルダを選択"
        };

        if (dialog.ShowDialog(this) == true)
        {
            OutputDirTextBox.Text = dialog.FolderName;
            SameFolderCheckBox.IsChecked = false;
        }
    }

    private void OpenOutputFolderButton_Click(object sender, RoutedEventArgs e)
    {
        var settings = ReadCurrentSettings();
        var folder = _lastOutputFolder;

        if (string.IsNullOrWhiteSpace(folder))
        {
            if (!settings.UseSameFolderAsInput && !string.IsNullOrWhiteSpace(settings.OutputDirectory))
            {
                folder = settings.OutputDirectory;
            }
            else if (_items.Count > 0)
            {
                folder = Path.GetDirectoryName(_items[0].InputPath);
            }
        }

        if (!string.IsNullOrWhiteSpace(folder) && Directory.Exists(folder))
        {
            try
            {
                Process.Start(new ProcessStartInfo("explorer.exe", $"\"{folder}\"") { UseShellExecute = true });
            }
            catch (Exception ex)
            {
                MessageBox.Show(this, $"フォルダを開けませんでした:\n{ex.Message}", "エラー", MessageBoxButton.OK, MessageBoxImage.Error);
            }
        }
        else
        {
            MessageBox.Show(this, "保存先フォルダがまだ存在しません。", "確認", MessageBoxButton.OK, MessageBoxImage.Information);
        }
    }

    private void CancelButton_Click(object sender, RoutedEventArgs e)
    {
        _cts?.Cancel();
        OverallStatusText.Text = "中止しています...";
    }

    private async void StartButton_Click(object sender, RoutedEventArgs e)
    {
        if (!_ffmpegPaths.IsAvailable || _ffmpegPaths.FfmpegPath == null)
        {
            MessageBox.Show(this,
                "ffmpeg.exe が見つかりません。\nAudioExtractor.exe と同じフォルダに ffmpeg.exe（および ffprobe.exe）を配置してから再起動してください。",
                "FFmpeg 未検出",
                MessageBoxButton.OK,
                MessageBoxImage.Warning);
            return;
        }

        if (_items.Count == 0)
        {
            MessageBox.Show(this, "変換する動画ファイルを1つ以上追加してください。", "確認", MessageBoxButton.OK, MessageBoxImage.Information);
            return;
        }

        var settings = ReadCurrentSettings();
        if (!settings.UseSameFolderAsInput && string.IsNullOrWhiteSpace(settings.OutputDirectory))
        {
            MessageBox.Show(this, "保存先フォルダを指定するか、「元ファイルと同じフォルダに保存」にチェックを入れてください。", "確認", MessageBoxButton.OK, MessageBoxImage.Information);
            return;
        }

        SaveSettings();

        _cts = new CancellationTokenSource();
        SetBusy(true);
        OverallProgressBar.Value = 0;

        foreach (var item in _items)
        {
            item.Status = "待機中";
            item.Progress = 0;
        }

        var total = _items.Count;
        var successCount = 0;
        var skipCount = 0;
        var failCount = 0;
        var canceled = false;

        try
        {
            for (var i = 0; i < total; i++)
            {
                _cts.Token.ThrowIfCancellationRequested();

                var item = _items[i];
                item.Status = "処理中...";
                OverallStatusText.Text = $"処理中 ({i + 1}/{total}): {item.FileName}";

                var index = i;
                var result = await AudioConverterService.ConvertAsync(
                    item,
                    settings,
                    _ffmpegPaths.FfmpegPath,
                    onProgress: pct =>
                    {
                        Dispatcher.Invoke(() =>
                        {
                            item.Progress = pct;
                            OverallProgressBar.Value = ((index + pct / 100.0) / total) * 100.0;
                        });
                    },
                    onLog: AppendLog,
                    cancellationToken: _cts.Token);

                if (result.Skipped)
                {
                    item.Status = "スキップ";
                    item.Progress = 100;
                    skipCount++;
                }
                else if (result.Success)
                {
                    item.Status = "完了";
                    item.Progress = 100;
                    item.OutputPath = result.OutputPath;
                    _lastOutputFolder = Path.GetDirectoryName(result.OutputPath);
                    successCount++;
                }
                else
                {
                    item.Status = "エラー";
                    item.Progress = 0;
                    failCount++;
                    AppendLog($"[エラー] {item.FileName}: {result.ErrorMessage}");
                }

                OverallProgressBar.Value = ((i + 1.0) / total) * 100.0;
            }
        }
        catch (OperationCanceledException)
        {
            canceled = true;
            foreach (var item in _items.Where(x => x.Status == "処理中..."))
            {
                item.Status = "中止";
            }
        }
        finally
        {
            _cts?.Dispose();
            _cts = null;
            SetBusy(false);
        }

        if (canceled)
        {
            OverallStatusText.Text = $"処理を中止しました（完了: {successCount} / スキップ: {skipCount} / エラー: {failCount}）";
        }
        else
        {
            OverallStatusText.Text = $"完了しました！（成功: {successCount} / スキップ: {skipCount} / エラー: {failCount}）";
            if (failCount > 0)
            {
                MessageBox.Show(this,
                    $"処理が完了しましたが、{failCount}件でエラーが発生しました。\n下部の「詳細ログ」をご確認ください。",
                    "完了（一部エラー）",
                    MessageBoxButton.OK,
                    MessageBoxImage.Warning);
            }
        }
    }
}
