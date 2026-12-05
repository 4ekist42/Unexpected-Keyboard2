package juloo.keyboard2.prefs;

import android.app.AlertDialog;
import android.content.Context;
import android.content.DialogInterface;
import android.content.SharedPreferences;
import android.preference.Preference;
import android.preference.PreferenceCategory;
import android.util.AttributeSet;
import android.view.View;
import android.view.ViewGroup;
import android.widget.CheckBox;
import android.widget.CompoundButton;
import android.widget.EditText;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import juloo.keyboard2.*;
import org.json.JSONArray;
import org.json.JSONException;

/** Allows to enter custom keys to be added to the keyboard. This shows up at
    the top of the "Add keys to the keyboard" option. */
public class CustomExtraKeysPreference extends ListGroupPreference<String>
{
  /** This pref stores a list of strings encoded as JSON. */
  public static final String KEY = "custom_extra_keys";
  static final ListGroupPreference.Serializer<String> SERIALIZER =
    new ListGroupPreference.StringSerializer();

  private boolean _listening = false;

  private final SharedPreferences.OnSharedPreferenceChangeListener _prefs_listener =
    new SharedPreferences.OnSharedPreferenceChangeListener() {
      public void onSharedPreferenceChanged(SharedPreferences prefs, String key)
      {
        if (KEY.equals(key))
          reload();
      }
    };

  public CustomExtraKeysPreference(Context context, AttributeSet attrs)
  {
    super(context, attrs);
    setKey(KEY);
  }

  /** Reload the list from the persisted preferences. The keyboard can change
      this preference while the settings screen is already open. */
  public void reload()
  {
    String input = getPersistedString(null);
    List<String> values = (input != null)
      ? load_from_string(input, SERIALIZER) : new ArrayList<String>();
    if (values != null)
      set_values(values, false);
  }

  @Override
  protected void onAttachedToActivity()
  {
    super.onAttachedToActivity();
    if (!_listening)
    {
      getPreferenceManager().getSharedPreferences()
        .registerOnSharedPreferenceChangeListener(_prefs_listener);
      _listening = true;
    }
    reload();
  }

  @Override
  protected void onPrepareForRemoval()
  {
    if (_listening)
    {
      getPreferenceManager().getSharedPreferences()
        .unregisterOnSharedPreferenceChangeListener(_prefs_listener);
      _listening = false;
    }
    super.onPrepareForRemoval();
  }

  public static Map<KeyValue, KeyboardData.PreferredPos> get(SharedPreferences prefs)
  {
    Map<KeyValue, KeyboardData.PreferredPos> kvs =
      new HashMap<KeyValue, KeyboardData.PreferredPos>();
    List<String> key_names = load_from_preferences(KEY, prefs, null, SERIALIZER);
    if (key_names != null)
    {
      for (String key_name : key_names)
        kvs.put(KeyValue.getKeyByName(key_name), KeyboardData.PreferredPos.DEFAULT);
    }
    return kvs;
  }

  /** Delete the values of all custom keys. If [keep_visual] is true, each key
      is replaced with the label that is visible on the keyboard. Otherwise,
      all custom keys are removed. */
  public static void delete_all(SharedPreferences prefs, boolean keep_visual)
  {
    List<String> key_names = load_from_preferences(KEY, prefs, null, SERIALIZER);
    List<String> remaining = new ArrayList<String>();
    if (keep_visual && key_names != null)
    {
      for (String key_name : key_names)
      {
        KeyValue kv = KeyValue.getKeyByName(key_name);
        if (kv.getKind() == KeyValue.Kind.Event
            && kv.getEvent() == KeyValue.Event.DELETE_CUSTOM_KEYS)
          remaining.add(key_name);
        else
        {
          String visible = visible_label(kv);
          if (!visible.isEmpty())
            remaining.add(string_key_value(visible));
        }
      }
    }
    // Erase the old value first so an interruption cannot leave the secret
    // values behind. Write synchronously so the erasure is durable.
    prefs.edit().remove(KEY).commit();
    if (keep_visual && !remaining.isEmpty())
    {
      SharedPreferences.Editor e = prefs.edit();
      save_to_preferences(KEY, e, remaining, SERIALIZER);
      e.commit();
    }
  }

  /** The part of [kv] that is visible on the keyboard. The keyboard view limits
      string keys to 3 characters. */
  static String visible_label(KeyValue kv)
  {
    String label = kv.getString();
    if (kv.getKind() == KeyValue.Kind.String && label.length() > 3)
      return label.substring(0, 3);
    return label;
  }

  /** Make a value that is parsed as a plain string key. */
  static String string_key_value(String label)
  {
    if (label.indexOf(':') < 0 && label.indexOf(',') < 0)
      return label;
    return ":str:'" + label.replace("'", "\\'") + "'";
  }

  String label_of_value(String value, int i)
  {
    return KeyValue.getKeyByName(value).getString();
  }

  /** Turn [value] into a key that deletes all custom keys. If [value] contains
      a symbol, keep it as the legend of the deletion key. */
  static String make_delete_key_value(String value)
  {
    value = value.trim();
    if (value.equals("delete_custom_keys") || value.equals("clear_custom_keys"))
      return value;
    int colon = value.indexOf(':');
    String symbol = (colon < 0) ? value : value.substring(0, colon);
    if (symbol.isEmpty())
      return "delete_custom_keys";
    return symbol + ":delete_custom_keys";
  }

  static boolean is_delete_key_value(String value)
  {
    if (value == null || value.isEmpty())
      return false;
    KeyValue kv = KeyValue.getKeyByName(value);
    return kv.getKind() == KeyValue.Kind.Event
      && kv.getEvent() == KeyValue.Event.DELETE_CUSTOM_KEYS;
  }

  /** Remove the deletion binding from [value] and keep its symbol. */
  static String remove_delete_key_value(String value)
  {
    value = value.trim();
    if (!is_delete_key_value(value))
      return value;
    int colon = value.indexOf(':');
    return (colon < 0) ? "" : value.substring(0, colon);
  }

  @Override
  void select(final SelectionCallback<String> callback, String old_value)
  {
    View content = View.inflate(getContext(), R.layout.dialog_custom_key, null);
    final EditText input = (EditText)content.findViewById(R.id.text);
    input.setText(old_value);
    final CheckBox delete_key = (CheckBox)content.findViewById(R.id.delete_key);
    delete_key.setChecked(is_delete_key_value(old_value));
    delete_key.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener(){
      public void onCheckedChanged(CompoundButton _button, boolean checked)
      {
        String value = input.getText().toString();
        input.setText(checked ? make_delete_key_value(value)
            : remove_delete_key_value(value));
        input.setSelection(input.getText().length());
      }
    });
    new AlertDialog.Builder(getContext())
      .setView(content)
      .setPositiveButton(android.R.string.ok, new DialogInterface.OnClickListener(){
        public void onClick(DialogInterface _dialog, int _which)
        {
          String k = input.getText().toString().trim();
          if (delete_key.isChecked())
            k = make_delete_key_value(k);
          if (!k.equals(""))
            callback.select(k);
        }
      })
      .setNegativeButton(android.R.string.cancel, null)
      .show();
  }

  @Override
  Serializer<String> get_serializer() { return SERIALIZER; }
}
