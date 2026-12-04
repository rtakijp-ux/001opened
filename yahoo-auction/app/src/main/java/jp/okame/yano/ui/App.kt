package jp.okame.yano.ui

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import jp.okame.yano.AppViewModel
import jp.okame.yano.MainActivity
import jp.okame.yano.Screen

@Composable
fun App(vm: AppViewModel, activity: MainActivity) {
    // Surface で背景と文字色（ダークモードでは明るい文字）を決める
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) { Screens(vm, activity) }
    if (vm.showGuide) GuideDialog(vm)
}

@Composable
private fun Screens(vm: AppViewModel, activity: MainActivity) {
    when (vm.screen) {
        Screen.BROWSER -> BrowserScreen(vm, activity)
        Screen.RESULTS -> ResultScreen(vm)
        Screen.SETTINGS -> SettingsScreen(vm)
        Screen.RULES -> RulesScreen(vm)
        Screen.LOG -> LogScreen(vm)
        Screen.SAVED -> SavedScreen(vm)
        Screen.ITEM -> vm.openItem?.let { ItemScreen(vm, it, activity) } ?: BrowserScreen(vm, activity)
    }
}
