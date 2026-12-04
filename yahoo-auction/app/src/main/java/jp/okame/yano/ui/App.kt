package jp.okame.yano.ui

import androidx.compose.runtime.Composable
import jp.okame.yano.AppViewModel
import jp.okame.yano.MainActivity
import jp.okame.yano.Screen

@Composable
fun App(vm: AppViewModel, activity: MainActivity) {
    when (vm.screen) {
        Screen.BROWSER -> BrowserScreen(vm, activity)
        Screen.RESULTS -> ResultScreen(vm)
        Screen.SETTINGS -> SettingsScreen(vm)
        Screen.RULES -> RulesScreen(vm)
        Screen.LOG -> LogScreen(vm)
        Screen.SAVED -> SavedScreen(vm)
        Screen.ITEM -> vm.openItem?.let { ItemScreen(vm, it, activity) } ?: BrowserScreen(vm, activity)
    }
    if (vm.showGuide) GuideDialog(vm)
}
