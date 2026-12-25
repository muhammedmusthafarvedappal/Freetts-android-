package com.freetts.tts;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.content.Intent;
import android.os.Bundle;
import android.text.util.Linkify;
import android.text.method.LinkMovementMethod;
import android.util.Log;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.RadioGroup;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

/** The one screen: About, voices, pitch, speed, Test, text, Speak, Stop, settings, safe mode. */
public class MainActivity extends Activity {
    private static final String TAG = "FreeTTS";

    private EditText textInput;
    private TextView pitchValue;
    private TextView rateValue;
    private SeekBar pitchBar;
    private SeekBar rateBar;
    private RadioGroup voiceGroup;
    private Speaker speaker;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        try {
            setContentView(R.layout.activity_main);
            speaker = new Speaker();
            bind();
        } catch (Throwable t) {
            Log.e(TAG, "could not build the screen", t);
        }
    }

    private void bind() {
        textInput = (EditText) findViewById(R.id.textInput);
        pitchValue = (TextView) findViewById(R.id.pitchValue);
        rateValue = (TextView) findViewById(R.id.rateValue);
        pitchBar = (SeekBar) findViewById(R.id.pitchBar);
        rateBar = (SeekBar) findViewById(R.id.rateBar);
        voiceGroup = (RadioGroup) findViewById(R.id.voiceGroup);

        Button about = (Button) findViewById(R.id.btnAbout);
        if (about != null) {
            about.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    showAbout();
                }
            });
        }

        if (voiceGroup != null) {
            voiceGroup.check(Prefs.VOICE_8.equals(Prefs.voice(this)) ? R.id.voice8 : R.id.voice16);
            voiceGroup.setOnCheckedChangeListener(new RadioGroup.OnCheckedChangeListener() {
                public void onCheckedChanged(RadioGroup group, int checkedId) {
                    try {
                        String v = checkedId == R.id.voice8 ? Prefs.VOICE_8 : Prefs.VOICE_16;
                        Prefs.get(MainActivity.this).edit().putString(Prefs.KEY_VOICE, v).apply();
                        if (speaker != null) {
                            speaker.stop();
                        }
                    } catch (Throwable t) {
                        Log.e(TAG, "voice change failed", t);
                    }
                }
            });
        }

        if (pitchBar != null) {
            pitchBar.setProgress(Prefs.pitch(this));
            updatePitchLabel(Prefs.pitch(this));
            pitchBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
                public void onProgressChanged(SeekBar bar, int progress, boolean fromUser) {
                    updatePitchLabel(progress);
                    Prefs.get(MainActivity.this).edit().putInt(Prefs.KEY_PITCH, progress).apply();
                }

                public void onStartTrackingTouch(SeekBar bar) {
                }

                public void onStopTrackingTouch(SeekBar bar) {
                }
            });
        }

        if (rateBar != null) {
            rateBar.setProgress(Prefs.rate(this));
            updateRateLabel(Prefs.rate(this));
            rateBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
                public void onProgressChanged(SeekBar bar, int progress, boolean fromUser) {
                    updateRateLabel(progress);
                    Prefs.get(MainActivity.this).edit().putInt(Prefs.KEY_RATE, progress).apply();
                }

                public void onStartTrackingTouch(SeekBar bar) {
                }

                public void onStopTrackingTouch(SeekBar bar) {
                }
            });
        }

        Button test = (Button) findViewById(R.id.btnTest);
        if (test != null) {
            test.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    speak(getString(R.string.test_sentence));
                }
            });
        }

        Button speakButton = (Button) findViewById(R.id.btnSpeak);
        if (speakButton != null) {
            speakButton.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    String text = textInput == null ? "" : textInput.getText().toString();
                    if (text.trim().length() == 0) {
                        Toast.makeText(MainActivity.this, R.string.nothing_to_say, Toast.LENGTH_SHORT).show();
                        return;
                    }
                    speak(text);
                }
            });
        }

        Button stop = (Button) findViewById(R.id.btnStop);
        if (stop != null) {
            stop.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    if (speaker != null) {
                        speaker.stop();
                    }
                    Toast.makeText(MainActivity.this, R.string.stopped, Toast.LENGTH_SHORT).show();
                }
            });
        }

        Button settings = (Button) findViewById(R.id.btnTtsSettings);
        if (settings != null) {
            settings.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    openTtsSettings();
                }
            });
        }

        Button share = (Button) findViewById(R.id.btnShareLog);
        if (share != null) {
            share.setOnClickListener(new View.OnClickListener() {
                public void onClick(View v) {
                    shareLog();
                }
            });
        }
    }

    private void shareLog() {
        try {
            String text = Diag.read(this);
            if (text == null || text.trim().length() == 0) {
                Toast.makeText(this, R.string.log_empty, Toast.LENGTH_LONG).show();
                return;
            }
            Intent send = new Intent(Intent.ACTION_SEND);
            send.setType("text/plain");
            send.putExtra(Intent.EXTRA_SUBJECT, "FreeTTS engine log");
            send.putExtra(Intent.EXTRA_TEXT, text);
            startActivity(Intent.createChooser(send, getString(R.string.share_log)));
        } catch (Throwable t) {
            Log.e(TAG, "could not share the log", t);
        }
    }

    private void updatePitchLabel(int value) {
        if (pitchValue != null) {
            pitchValue.setText(getString(R.string.pitch_value, Integer.valueOf(value)));
        }
    }

    private void updateRateLabel(int value) {
        if (rateValue != null) {
            rateValue.setText(getString(R.string.rate_value, Integer.valueOf(value)));
        }
    }

    private void speak(String text) {
        if (Prefs.safeMode(this)) {
            Toast.makeText(this, R.string.safe_mode, Toast.LENGTH_LONG).show();
            return;
        }
        if (speaker == null) {
            return;
        }
        if (!EngineHost.isLoaded("ui", Prefs.voice(this))) {
            Toast.makeText(this, R.string.loading_voice, Toast.LENGTH_SHORT).show();
        }
        speaker.speak(this, text, new Speaker.Callback() {
            public void onDone(final boolean error) {
                runOnUiThread(new Runnable() {
                    public void run() {
                        if (error) {
                            Toast.makeText(MainActivity.this, R.string.engine_failed, Toast.LENGTH_LONG).show();
                        }
                    }
                });
            }
        });
    }

    private void openTtsSettings() {
        try {
            Intent i = new Intent("com.android.settings.TTS_SETTINGS");
            startActivity(i);
            return;
        } catch (Throwable ignored) {
            // fall through to the accessibility settings
        }
        try {
            startActivity(new Intent(android.provider.Settings.ACTION_ACCESSIBILITY_SETTINGS));
        } catch (Throwable t) {
            Toast.makeText(this, R.string.no_tts_settings, Toast.LENGTH_LONG).show();
        }
    }

    private void showAbout() {
        try {
            TextView body = new TextView(this);
            body.setText(R.string.about_text);
            body.setTextSize(16f);
            Linkify.addLinks(body, Linkify.ALL);
            body.setMovementMethod(LinkMovementMethod.getInstance());
            int pad = (int) (16 * getResources().getDisplayMetrics().density);
            body.setPadding(pad, pad, pad, pad);
            ScrollView scroll = new ScrollView(this);
            scroll.addView(body, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT));
            new AlertDialog.Builder(this)
                    .setTitle(R.string.about_title)
                    .setView(scroll)
                    .setPositiveButton(R.string.close, new DialogInterface.OnClickListener() {
                        public void onClick(DialogInterface dialog, int which) {
                            dialog.dismiss();
                        }
                    })
                    .show();
        } catch (Throwable t) {
            Log.e(TAG, "about dialog failed", t);
        }
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        try {
            super.onSaveInstanceState(outState);
            if (textInput != null) {
                outState.putString("typed_text", textInput.getText().toString());
            }
        } catch (Throwable t) {
            Log.e(TAG, "could not save state", t);
        }
    }

    @Override
    protected void onRestoreInstanceState(Bundle state) {
        try {
            super.onRestoreInstanceState(state);
            if (state != null && textInput != null) {
                String typed = state.getString("typed_text");
                if (typed != null) {
                    textInput.setText(typed);
                }
            }
        } catch (Throwable t) {
            Log.e(TAG, "could not restore state", t);
        }
    }

    @Override
    protected void onStop() {
        try {
            if (speaker != null) {
                speaker.stop();
            }
            EngineHost.release("ui");
        } catch (Throwable t) {
            Log.e(TAG, "onStop failed", t);
        }
        super.onStop();
    }
}
