package jp.okame.yano.core

import java.io.File

/** shared/ と shared-tests/ を Android アプリのテストからも読む（JS 側と同じ見本で確かめる）。 */
object TestFiles {
    private val root: File by lazy {
        var d: File? = File("").absoluteFile
        while (d != null && !File(d, "shared/yano-rules.json").exists()) d = d.parentFile
        d ?: error("shared/yano-rules.json not found")
    }
    fun rules(): Rules = Rules.parse(File(root, "shared/yano-rules.json").readText())
    fun fixture(name: String): String = File(root, "shared-tests/fixtures/$name").readText()
}
