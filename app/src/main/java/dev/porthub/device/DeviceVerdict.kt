package dev.porthub.device

/** The first-run guide's plain answer to "will this work here?". [fine] games have nothing known against them. */
data class DeviceVerdict(val good: Boolean, val title: String, val all: Int, val fine: Int, val doubtful: Int, val unfit: Int, val unknown: Int = 0) {
    companion object {
        /** [fits]: how each game PortHub can set up fits this device. */
        fun of(fits: List<Fit>): DeviceVerdict {
            val all = fits.size
            val unfit = fits.count { it == Fit.UNFIT }
            val doubtful = fits.count { it == Fit.LIMITED }
            val unknown = fits.count { it == Fit.UNKNOWN }
            val fine = all - unfit - doubtful - unknown
            val title = when {
                all == 0 -> "No games to assess"
                unknown == all -> "Compatibility unknown"
                fine == 0 -> "No confirmed matches"
                fine == all -> "Your device suits every game"
                fine * 4 >= all * 3 -> "Your device suits most games"
                fine * 2 >= all -> "Your device suits many games"
                else -> "Your device suits some games"
            }
            return DeviceVerdict(fine > 0 && fine * 2 >= all, title, all, fine, doubtful, unfit, unknown)
        }
    }
}

// The model identifies the tuning advice only. Actual ABI, driver and runtime checks remain authoritative.
internal fun DeviceProfile.isOnePlus13s() = manufacturer.equals("oneplus", true) &&
    (model.equals("CPH2723", true) || model.equals("OnePlus 13s", true))
