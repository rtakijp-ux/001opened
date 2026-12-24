using System.IO;
using System.Text.Json;
using AudioExtractor.Models;

namespace AudioExtractor.Services;

/// <summary>
/// ポータブル設定ストア。レジストリや AppData を使わず、実行ファイルと同じフォルダの settings.json に保存する。
/// </summary>
public static class SettingsStore
{
    private static readonly JsonSerializerOptions JsonOptions = new()
    {
        WriteIndented = true
    };

    private static string SettingsPath => Path.Combine(AppContext.BaseDirectory, "settings.json");

    public static ConversionSettings Load()
    {
        try
        {
            if (File.Exists(SettingsPath))
            {
                var json = File.ReadAllText(SettingsPath);
                return JsonSerializer.Deserialize<ConversionSettings>(json, JsonOptions) ?? new ConversionSettings();
            }
        }
        catch
        {
            // 読み込み失敗時はデフォルト設定で継続
        }

        return new ConversionSettings();
    }

    public static void Save(ConversionSettings settings)
    {
        try
        {
            var json = JsonSerializer.Serialize(settings, JsonOptions);
            File.WriteAllText(SettingsPath, json);
        }
        catch
        {
            // 書き込み不可フォルダ（USB読み取り専用等）では黙ってスキップし権限を要求しない
        }
    }
}
