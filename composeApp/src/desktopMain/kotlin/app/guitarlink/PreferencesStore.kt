package app.guitarlink

import app.guitarlink.rig.SettingsStore
import java.util.prefs.Preferences

/** The rig's settings in the user's macOS preferences (~/Library/Preferences). */
class PreferencesStore(private val prefs: Preferences = Preferences.userRoot().node("app/guitarlink")) : SettingsStore {
    override fun get(key: String): String? = prefs.get(key, null)
    override fun put(key: String, value: String?) {
        if (value == null) prefs.remove(key) else prefs.put(key, value)
        prefs.flush()
    }
}
