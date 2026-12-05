package juloo.keyboard2;

import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.os.Build;
import android.os.Bundle;
import android.preference.Preference;
import android.preference.PreferenceActivity;
import android.preference.PreferenceManager;
import juloo.keyboard2.prefs.CustomExtraKeysPreference;

public class SettingsActivity extends PreferenceActivity
{
  @Override
  public void onCreate(Bundle savedInstanceState)
  {
    super.onCreate(savedInstanceState);
    // The preferences can't be read when in direct-boot mode. Avoid crashing
    // and don't allow changing the settings.
    // Run the config migration on this prefs as it might be different from the
    // one used by the keyboard, which have been migrated.
    try
    {
      Config.migrate(getPreferenceManager().getSharedPreferences());
    }
    catch (Exception _e) { fallbackEncrypted(); return; }
    sync_custom_keys();
    addPreferencesFromResource(R.xml.settings);

    boolean foldableDevice = FoldStateTracker.isFoldableDevice(this);
    findPreference("margin_bottom_portrait_unfolded").setEnabled(foldableDevice);
    findPreference("margin_bottom_landscape_unfolded").setEnabled(foldableDevice);
    findPreference("horizontal_margin_portrait_unfolded").setEnabled(foldableDevice);
    findPreference("horizontal_margin_landscape_unfolded").setEnabled(foldableDevice);
    findPreference("keyboard_height_unfolded").setEnabled(foldableDevice);
    findPreference("keyboard_height_landscape_unfolded").setEnabled(foldableDevice);
  }

  /** The keyboard and the settings screen can use different preference
      stores. Use the keyboard store as the source of truth for custom keys so
      old values cannot reappear in the settings screen. */
  private void sync_custom_keys()
  {
    SharedPreferences settings_prefs = getPreferenceManager().getSharedPreferences();
    SharedPreferences keyboard_prefs = DirectBootAwarePreferences.get_shared_preferences(this);
    if (settings_prefs == keyboard_prefs)
      return;
    String value = keyboard_prefs.getString(CustomExtraKeysPreference.KEY, null);
    SharedPreferences.Editor e = settings_prefs.edit();
    if (value == null)
      e.remove(CustomExtraKeysPreference.KEY);
    else
      e.putString(CustomExtraKeysPreference.KEY, value);
    e.commit();
  }

  @Override
  protected void onResume()
  {
    super.onResume();
    Preference custom_keys = findPreference(CustomExtraKeysPreference.KEY);
    if (custom_keys instanceof CustomExtraKeysPreference)
      ((CustomExtraKeysPreference)custom_keys).reload();
  }

  void fallbackEncrypted()
  {
    // Can't communicate with the user here.
    finish();
  }

  protected void onStop()
  {
    DirectBootAwarePreferences
      .copy_preferences_to_protected_storage(this,
          getPreferenceManager().getSharedPreferences());
    super.onStop();
  }
}
