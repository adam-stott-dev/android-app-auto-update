package io.github.adamstottdev.updater

/**
 * Chooses which file of a release to install. The default, [AssetSelector.Default], picks
 * the APK that fits the device; supply your own for unusual naming.
 */
fun interface AssetSelector {
    /**
     * Returns the asset to install from [candidates] (the release's files that match the
     * config's assetPattern), or null if none fits this device.
     */
    fun select(release: ReleaseInfo, candidates: List<ReleaseAsset>, device: DeviceInfo): ReleaseAsset?

    companion object {
        /**
         * Picks by the names of the files:
         * - CPU type: a file naming another CPU type (for example "x86" on an ARM TV) is never
         *   chosen; one naming this device's type is preferred over a universal one.
         *   Recognises arm64-v8a/arm64/aarch64, armeabi-v7a/armv7/armeabi, x86_64/x64 and x86.
         * - Device type: on a TV, files named "phone" or "mobile" are skipped and ones named
         *   "tv" are preferred; elsewhere files named "tv" are skipped.
         * - Otherwise the first matching file wins.
         */
        val Default = AssetSelector { _, candidates, device -> DefaultSelection.pick(candidates, device) }
    }
}

internal object DefaultSelection {
    private val abiTokens = linkedMapOf(
        "x86_64" to listOf("x86_64", "x86-64", "x64", "amd64"),
        "arm64-v8a" to listOf("arm64-v8a", "arm64_v8a", "arm64", "aarch64"),
        "armeabi-v7a" to listOf("armeabi-v7a", "armeabi_v7a", "armv7", "armeabi", "arm32"),
        "x86" to listOf("x86", "i686"),
    )
    private val tvTokens = listOf("tv", "androidtv", "android-tv", "leanback", "googletv")
    private val handheldTokens = listOf("phone", "mobile", "handheld")

    /** The CPU type a file name is for, or null for a universal file. */
    fun abiOf(name: String): String? {
        val n = name.lowercase()
        for ((abi, tokens) in abiTokens) if (tokens.any { has(n, it) }) return abi
        return null
    }

    fun isTvFile(name: String) = tvTokens.any { has(name.lowercase(), it) }
    fun isHandheldFile(name: String) = handheldTokens.any { has(name.lowercase(), it) }

    fun pick(candidates: List<ReleaseAsset>, device: DeviceInfo): ReleaseAsset? {
        val abis = device.supportedAbis.map { it.lowercase() }
        return candidates
            .filter { a ->
                val abi = abiOf(a.name)
                (abi == null || abi in abis) &&
                    !(device.isTv && isHandheldFile(a.name) && !isTvFile(a.name)) &&
                    !(!device.isTv && isTvFile(a.name) && !isHandheldFile(a.name))
            }
            .withIndex()
            .minWithOrNull(compareBy<IndexedValue<ReleaseAsset>>(
                { abiOf(it.value.name)?.let { abi -> abis.indexOf(abi) } ?: abis.size }, // own CPU first, universal next
                { if (device.isTv && isTvFile(it.value.name)) 0 else 1 },
                { it.index },
            ))?.value
    }

    /** [token] appears in [name] as a whole word (not inside another word). */
    private fun has(name: String, token: String): Boolean {
        var from = 0
        while (true) {
            val i = name.indexOf(token, from)
            if (i < 0) return false
            val before = if (i == 0) ' ' else name[i - 1]
            val after = if (i + token.length >= name.length) ' ' else name[i + token.length]
            if (!before.isLetterOrDigit() && !after.isLetterOrDigit()) return true
            from = i + 1
        }
    }
}
