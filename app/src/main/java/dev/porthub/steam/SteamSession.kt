package dev.porthub.steam

/** Owned by SteamManager under its monitor. Secrets never appear in a generated toString. */
internal class SteamSession {
    class Login(val account: String, val token: String, val guard: String?)
    @Volatile var generation = 0L
        private set
    @Volatile var remember = false
        private set
    var pending: Login? = null
        private set
    var active: Login? = null
        private set

    fun start(persist: Boolean): Long {
        pending = null
        active = null
        remember = persist
        return ++generation
    }

    fun stage(attempt: Long, login: Login): Boolean {
        if (attempt != generation) return false
        pending = login
        return true
    }

    fun accept(save: (Login) -> Unit): Login? {
        val login = pending ?: return null
        pending = null
        if (remember && active !== login) save(login)
        active = login
        return login
    }

    fun current(epoch: Long) = epoch == generation && active != null
}
