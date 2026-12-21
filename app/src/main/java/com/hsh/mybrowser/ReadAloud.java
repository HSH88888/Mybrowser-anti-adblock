package com.hsh.mybrowser;

import android.app.AlertDialog;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.speech.tts.TextToSpeech;
import android.speech.tts.UtteranceProgressListener;
import android.speech.tts.Voice;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.SeekBar;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import org.json.JSONTokener;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/** 읽어주기 (휴대폰 내장 음성: 속도·목소리·선택 글 읽기) */
final class ReadAloud implements Feature {
    final MainActivity a;

    ReadAloud(MainActivity a) {
        this.a = a;
    }

    // 읽어주기 (휴대폰 내장 음성)
    TextToSpeech tts;
    boolean ttsReady = false;
    Runnable ttsOnReady;
    final List<String> ttsChunks = new ArrayList<>();
    int ttsIndex = 0;
    boolean ttsPaused = false;
    String ttsTitle = "";
    String ttsUtterance = "";
    int ttsSeq = 0;
    LinearLayout ttsBar;
    TextView ttsPlayBtn, ttsProgress, ttsSpeedBtn;
    static final float[] TTS_RATES = {0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 1.75f, 2.0f};

    // ------------------------------------------------------------------ 읽어주기 (휴대폰 내장 음성)

    static final int MENU_READ_SELECTION = 9001;

    interface TextCallback {
        void onText(String text);
    }

    void evalText(String js, TextCallback cb) {
        a.web.evaluateJavascript(js, value -> {
            String text = "";
            try {
                Object o = new JSONTokener(value).nextValue();
                if (o instanceof String) text = (String) o;
            } catch (Exception ignored) {
            }
            cb.onText(text);
        });
    }

    TextView chip(String text, View.OnClickListener l) {
        TextView t = new TextView(a);
        t.setText(text);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        t.setTextColor(a.color(R.color.on_surface));
        t.setPadding(a.dp(14), a.dp(9), a.dp(14), a.dp(9));
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(a.color(R.color.surface_variant));
        bg.setCornerRadius(a.dp(18));
        t.setBackground(bg);
        t.setOnClickListener(l);
        return t;
    }

    private AlertDialog settingsDialog;

    /** 앱 끝: 음성 엔진 정리 */
    @Override
    public void onDestroy() {
        if (settingsDialog != null && settingsDialog.isShowing()) settingsDialog.dismiss();
        settingsDialog = null;
        ttsReady = false;
        ttsOnReady = null;
        if (tts != null) {
            tts.shutdown();
            tts = null;
        }
    }

    boolean ttsActive() {
        return !ttsChunks.isEmpty();
    }

    float ttsRate() {
        return a.prefs.getFloat(Prefs.TTS_RATE, 1.0f);
    }

    float ttsPitch() {
        return a.prefs.getFloat(Prefs.TTS_PITCH, 1.0f);
    }

    /** 하단 🔊 버튼 */
    void showReadMenu() {
        final boolean reading = ttsActive();
        String[] items = reading
                ? new String[]{"⏹ 읽기 그만", "📄 페이지 처음부터 다시 읽기", "✏️ 선택한 글자만 읽기", "⚙️ 읽기 설정 (속도·목소리)"}
                : new String[]{"📄 페이지 전체 읽기", "✏️ 선택한 글자만 읽기", "⚙️ 읽기 설정 (속도·목소리)"};
        new AlertDialog.Builder(a)
                .setTitle("🔊 읽어주기")
                .setItems(items, (d, which) -> {
                    int w = reading ? which : which + 1;
                    switch (w) {
                        case 0:
                            stopReading();
                            break;
                        case 1:
                            readPageAloud();
                            break;
                        case 2:
                            readSelection();
                            break;
                        default:
                            showTtsSettings();
                    }
                })
                .show();
    }

    void readPageAloud() {
        if (MainActivity.isHome(a.currentUrl)) {
            a.toast("웹페이지를 연 다음 눌러 주세요");
            return;
        }
        evalText(Js.PAGE_TEXT, text -> {
            if (text.trim().length() < 10) {
                a.toast("이 페이지에서 읽을 글을 찾지 못했어요");
                return;
            }
            startReading(text, a.web.getTitle() == null ? "페이지" : a.web.getTitle());
        });
    }

    void readSelection() {
        evalText(Js.SELECTION, text -> {
            if (text.trim().isEmpty()) {
                a.toast("먼저 읽을 글자를 길게 눌러 선택해 주세요");
                return;
            }
            startReading(text, "선택한 글");
        });
    }

    /** 음성 엔진 준비 (처음 한 번) */
    void ensureTts(Runnable then) {
        if (tts != null && ttsReady) {
            then.run();
            return;
        }
        ttsOnReady = then;
        if (tts != null) return;
        String engine = Prefs.ttsEngine(a.prefs);
        TextToSpeech.OnInitListener l = status -> a.ui.post(() -> {
            if (tts == null) return;
            ttsReady = status == TextToSpeech.SUCCESS;
            if (!ttsReady) {
                a.toast("이 휴대폰의 음성 읽기 기능을 쓸 수 없어요");
                tts.shutdown();
                tts = null;
                ttsOnReady = null;
                return;
            }
            tts.setOnUtteranceProgressListener(new UtteranceProgressListener() {
                @Override
                public void onStart(String id) {
                }

                @Override
                public void onDone(String id) {
                    a.ui.post(() -> onChunkDone(id));
                }

                @Override
                @SuppressWarnings("deprecation")
                public void onError(String id) {
                    a.ui.post(() -> onChunkDone(id));
                }
            });
            applyVoiceSettings(true);
            Runnable r = ttsOnReady;
            ttsOnReady = null;
            if (r != null) r.run();
        });
        tts = engine.isEmpty() ? new TextToSpeech(a, l) : new TextToSpeech(a, l, engine);
    }

    /** 저장된 속도·높낮이·목소리를 적용 (korean=false면 영어 기본 목소리) */
    void applyVoiceSettings(boolean korean) {
        if (tts == null) return;
        tts.setSpeechRate(ttsRate());
        tts.setPitch(ttsPitch());
        if (!korean) {
            tts.setLanguage(Locale.US);
            return;
        }
        String name = Prefs.ttsVoice(a.prefs);
        Voice chosen = null;
        if (!name.isEmpty()) {
            for (Voice v : koreanVoices()) {
                if (v.getName().equals(name)) chosen = v;
            }
        }
        if (chosen != null) tts.setVoice(chosen);
        else tts.setLanguage(Locale.KOREAN);
    }

    List<Voice> koreanVoices() {
        List<Voice> out = new ArrayList<>();
        Set<Voice> all = null;
        try {
            all = tts.getVoices();
        } catch (Exception ignored) {
        }
        if (all == null) return out;
        for (Voice v : all) {
            if (v.getLocale() == null || !"ko".equals(v.getLocale().getLanguage())) continue;
            Set<String> f = v.getFeatures();
            if (f != null && f.contains(TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED)) continue;
            out.add(v);
        }
        Collections.sort(out, (a, b) -> {
            if (a.isNetworkConnectionRequired() != b.isNetworkConnectionRequired()) {
                return a.isNetworkConnectionRequired() ? 1 : -1;
            }
            return a.getName().compareTo(b.getName());
        });
        return out;
    }

    /** 목소리 이름으로 남성·여성을 짐작 (엔진이 성별 정보를 주지 않음) */
    static String genderOf(Voice v) {
        StringBuilder sb = new StringBuilder(v.getName().toLowerCase(Locale.ROOT));
        if (v.getFeatures() != null) {
            for (String f : v.getFeatures()) sb.append(' ').append(f.toLowerCase(Locale.ROOT));
        }
        String all = sb.toString();
        if (all.contains("female") || all.contains("smtf") || all.contains("-ism") || all.contains("-kob")
                || all.contains("woman")) return "여성";
        if (all.contains("male") || all.contains("smtm") || all.contains("-koc") || all.contains("-kod")
                || all.contains("man")) return "남성";
        return "";
    }

    void startReading(String text, String title) {
        ensureTts(() -> {
            ttsChunks.clear();
            ttsChunks.addAll(splitForSpeech(text, 350));
            if (ttsChunks.isEmpty()) return;
            ttsIndex = 0;
            ttsPaused = false;
            ttsTitle = title;
            // 한글이 적으면 영어 목소리로
            String head = text.length() > 600 ? text.substring(0, 600) : text;
            int hangul = 0;
            for (int i = 0; i < head.length(); i++) {
                char ch = head.charAt(i);
                if (ch >= 0xAC00 && ch <= 0xD7A3) hangul++;
            }
            applyVoiceSettings(hangul * 10 >= head.length() / 2);
            speakCurrent();
            ttsBar.setVisibility(View.VISIBLE);
        });
    }

    void speakCurrent() {
        if (!ttsActive() || tts == null) return;
        ttsUtterance = "myb_" + (++ttsSeq);
        tts.speak(ttsChunks.get(ttsIndex), TextToSpeech.QUEUE_FLUSH, null, ttsUtterance);
        updateTtsBar();
        updateReadingService(true);
    }

    void onChunkDone(String id) {
        if (!id.equals(ttsUtterance) || ttsPaused || !ttsActive()) return;
        ttsIndex++;
        if (ttsIndex < ttsChunks.size()) {
            speakCurrent();
        } else {
            stopReading();
            a.toast("다 읽었어요");
        }
    }

    void ttsPause() {
        if (!ttsActive() || ttsPaused) return;
        ttsPaused = true;
        ttsUtterance = "";
        if (tts != null) tts.stop();
        updateTtsBar();
        updateReadingService(false);
    }

    void ttsResume() {
        if (!ttsActive()) return;
        ttsPaused = false;
        speakCurrent();
    }

    void ttsMove(int delta) {
        if (!ttsActive()) return;
        ttsIndex = Math.max(0, Math.min(ttsChunks.size() - 1, ttsIndex + delta));
        ttsPaused = false;
        speakCurrent();
    }

    void stopReading() {
        ttsChunks.clear();
        ttsPaused = false;
        ttsUtterance = "";
        if (tts != null) tts.stop();
        if (ttsBar != null) ttsBar.setVisibility(View.GONE);
        if (!a.mediaPlaying) a.stopPlaybackService();
    }

    // (1.0.88: 하단 🔊 칸은 없앴다 — 읽어주기는 더보기 팝업의 '읽어주기' 줄이 연다. ToolsSheet)

    /** 화면이 꺼져도 계속 읽도록 알림·잠금화면 조작 연결 */
    void updateReadingService(boolean playing) {
        Intent i = new Intent(a, PlaybackService.class)
                .setAction(PlaybackService.ACTION_UPDATE)
                .putExtra(PlaybackService.EXTRA_TITLE, "🔊 " + ttsTitle)
                .putExtra(PlaybackService.EXTRA_PLAYING, playing);
        a.sendPlayback(i); // 실패하면 로그 + 토스트 한 번
    }

    static List<String> splitForSpeech(String text, int max) {
        List<String> out = new ArrayList<>();
        StringBuilder cur = new StringBuilder();
        for (String part : text.split("(?<=[.!?。…\\n])")) {
            String line = part.trim().isEmpty() ? "" : part;
            if (line.isEmpty()) continue;
            if (cur.length() + line.length() > max && cur.length() > 0) {
                out.add(cur.toString());
                cur.setLength(0);
            }
            if (line.length() > max) {
                for (int i = 0; i < line.length(); i += max) {
                    out.add(line.substring(i, Math.min(line.length(), i + max)));
                }
            } else {
                cur.append(line);
            }
        }
        if (cur.length() > 0) out.add(cur.toString());
        return out;
    }

    static String rateText(float r) {
        String t = String.format(Locale.ROOT, "%.2f", r);
        while (t.endsWith("0")) t = t.substring(0, t.length() - 1);
        if (t.endsWith(".")) t = t + "0";
        return t + "배";
    }

    void updateTtsBar() {
        if (ttsBar == null) return;
        ttsPlayBtn.setText(ttsPaused ? "▶" : "⏸");
        ttsProgress.setText((ttsIndex + 1) + "/" + ttsChunks.size());
        ttsSpeedBtn.setText(rateText(ttsRate()));
    }

    TextView barButton(String text, View.OnClickListener l) {
        TextView t = new TextView(a);
        t.setText(text);
        t.setTextColor(Color.WHITE);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
        t.setGravity(Gravity.CENTER);
        t.setMinWidth(a.dp(38));
        t.setPadding(a.dp(8), a.dp(8), a.dp(8), a.dp(8));
        TypedValue tv = new TypedValue();
        a.getTheme().resolveAttribute(android.R.attr.selectableItemBackgroundBorderless, tv, true);
        t.setBackgroundResource(tv.resourceId);
        t.setOnClickListener(l);
        return t;
    }

    void buildTtsBar(LinearLayout main) {
        ttsBar = new LinearLayout(a);
        ttsBar.setOrientation(LinearLayout.HORIZONTAL);
        ttsBar.setGravity(Gravity.CENTER);
        ttsBar.setPadding(a.dp(6), a.dp(2), a.dp(6), a.dp(2));
        ttsBar.setBackgroundColor(0xFF2A2A2E);

        ttsBar.addView(barButton("⏮", v -> ttsMove(-1)));
        ttsPlayBtn = barButton("⏸", v -> {
            if (ttsPaused) ttsResume();
            else ttsPause();
        });
        ttsBar.addView(ttsPlayBtn);
        ttsBar.addView(barButton("⏭", v -> ttsMove(1)));

        ttsProgress = new TextView(a);
        ttsProgress.setTextColor(0xFFBBBBBB);
        ttsProgress.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        ttsProgress.setPadding(a.dp(4), 0, a.dp(4), 0);
        ttsBar.addView(ttsProgress);

        ttsSpeedBtn = barButton("1.0배", v -> {
            float cur = ttsRate();
            int idx = 2;
            for (int i = 0; i < TTS_RATES.length; i++) if (Math.abs(TTS_RATES[i] - cur) < 0.01f) idx = i;
            float next = TTS_RATES[(idx + 1) % TTS_RATES.length];
            a.prefs.edit().putFloat(Prefs.TTS_RATE, next).apply();
            if (tts != null) tts.setSpeechRate(next);
            if (ttsActive() && !ttsPaused) speakCurrent();
            else updateTtsBar();
        });
        ttsSpeedBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        ttsSpeedBtn.setOnLongClickListener(v -> {
            showTtsSettings();
            return true;
        });
        ttsBar.addView(ttsSpeedBtn);
        ttsBar.addView(barButton("⚙", v -> showTtsSettings()));
        ttsBar.addView(barButton("✕", v -> stopReading()));

        ttsBar.setVisibility(View.GONE);
        // 하단 메뉴 바로 위에 붙임 (페이지를 가리지 않고 웹 화면이 그만큼 줄어듦)
        main.addView(ttsBar, main.indexOfChild(a.divider), new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
    }

    /**
     * 덮기(오버레이) 모드에서 하단 7칸이 읽어주기 줄을 가리지 않게 그 높이만큼 아래 여백을 준다 (2.0.25).
     * 자리를 차지한 고정 막대(MODE_NONE)로 돌아가면 0 — FullscreenBar.applyP가 높이가 바뀔 때만 부른다.
     */
    void setBottomInset(int px) {
        if (ttsBar == null) return;
        ViewGroup.LayoutParams lp = ttsBar.getLayoutParams();
        if (!(lp instanceof LinearLayout.LayoutParams)) return;
        LinearLayout.LayoutParams llp = (LinearLayout.LayoutParams) lp;
        int want = Math.max(0, px);
        if (llp.bottomMargin == want) return;
        llp.bottomMargin = want;
        ttsBar.setLayoutParams(llp);
    }

    TextView settingLabel(String text) {
        TextView t = new TextView(a);
        t.setText(text);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        t.setTypeface(Typeface.DEFAULT_BOLD);
        t.setTextColor(a.color(R.color.on_surface));
        t.setPadding(0, a.dp(16), 0, a.dp(6));
        return t;
    }

    void previewVoice() {
        if (tts == null) return;
        tts.speak("안녕하세요. 이 목소리로 읽어 드릴게요.", TextToSpeech.QUEUE_FLUSH, null, "preview");
    }

    /** 읽기 설정: 속도·높낮이·남성/여성·목소리·음성 엔진 */
    void showTtsSettings() {
        ensureTts(() -> {
            final boolean wasReading = ttsActive() && !ttsPaused;
            if (wasReading) ttsPause();
            applyVoiceSettings(true);

            ScrollView scroll = new ScrollView(a);
            LinearLayout box = new LinearLayout(a);
            box.setOrientation(LinearLayout.VERTICAL);
            box.setPadding(a.dp(22), a.dp(4), a.dp(22), a.dp(8));
            scroll.addView(box);

            // 속도
            final TextView rateLabel = settingLabel("");
            box.addView(rateLabel);
            SeekBar rateBar = new SeekBar(a);
            rateBar.setMax(TTS_RATES.length - 1);
            int rIdx = 2;
            for (int i = 0; i < TTS_RATES.length; i++) if (Math.abs(TTS_RATES[i] - ttsRate()) < 0.01f) rIdx = i;
            rateBar.setProgress(rIdx);
            rateLabel.setText("읽는 속도: " + rateText(TTS_RATES[rIdx]));
            rateBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
                @Override
                public void onProgressChanged(SeekBar sb, int p, boolean fromUser) {
                    rateLabel.setText("읽는 속도: " + rateText(TTS_RATES[p]));
                }

                @Override
                public void onStartTrackingTouch(SeekBar sb) {
                }

                @Override
                public void onStopTrackingTouch(SeekBar sb) {
                    a.prefs.edit().putFloat(Prefs.TTS_RATE, TTS_RATES[sb.getProgress()]).apply();
                    if (tts != null) tts.setSpeechRate(TTS_RATES[sb.getProgress()]);
                    previewVoice();
                }
            });
            box.addView(rateBar);

            // 높낮이
            final TextView pitchLabel = settingLabel("");
            box.addView(pitchLabel);
            final SeekBar pitchBar = new SeekBar(a);
            pitchBar.setMax(10);
            pitchBar.setProgress(Math.round((ttsPitch() - 0.5f) * 10f));
            final String[] pitchWords = {"아주 낮게", "낮게", "조금 낮게", "보통", "조금 높게", "높게", "아주 높게"};
            final Runnable updPitch = () -> {
                int p = pitchBar.getProgress();
                int w = p <= 1 ? 0 : p <= 3 ? 1 : p == 4 ? 2 : p == 5 ? 3 : p == 6 ? 4 : p <= 8 ? 5 : 6;
                pitchLabel.setText("목소리 높낮이: " + pitchWords[w]);
            };
            updPitch.run();
            pitchBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
                @Override
                public void onProgressChanged(SeekBar sb, int p, boolean fromUser) {
                    updPitch.run();
                }

                @Override
                public void onStartTrackingTouch(SeekBar sb) {
                }

                @Override
                public void onStopTrackingTouch(SeekBar sb) {
                    float pitch = 0.5f + sb.getProgress() / 10f;
                    a.prefs.edit().putFloat(Prefs.TTS_PITCH, pitch).apply();
                    if (tts != null) tts.setPitch(pitch);
                    previewVoice();
                }
            });
            box.addView(pitchBar);

            // 목소리
            box.addView(settingLabel("목소리"));
            final List<Voice> voices = koreanVoices();
            final RadioGroup voiceGroup = new RadioGroup(a);

            LinearLayout quick = new LinearLayout(a);
            quick.setOrientation(LinearLayout.HORIZONTAL);
            LinearLayout.LayoutParams ql = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            ql.rightMargin = a.dp(8);
            String[][] genders = {{"👩 여성 목소리", "여성"}, {"👨 남성 목소리", "남성"}};
            for (String[] g : genders) {
                quick.addView(chip(g[0], v -> {
                    Voice found = null;
                    for (Voice vc : voices) if (genderOf(vc).equals(g[1])) { found = vc; break; }
                    if (found != null) {
                        a.prefs.edit().putString(Prefs.TTS_VOICE, found.getName()).putFloat(Prefs.TTS_PITCH, 1.0f).apply();
                        pitchBar.setProgress(5);
                        int idx = voices.indexOf(found);
                        if (idx >= 0) {
                            int vid = idForTag(voiceGroup, idx);
                            if (vid != View.NO_ID) voiceGroup.check(vid);
                        }
                    } else {
                        // 이 엔진에 성별 구분 목소리가 없으면 높낮이로 바꿈
                        float pitch = "여성".equals(g[1]) ? 1.2f : 0.8f;
                        a.prefs.edit().putFloat(Prefs.TTS_PITCH, pitch).apply();
                        pitchBar.setProgress(Math.round((pitch - 0.5f) * 10f));
                        a.toast("이 음성 엔진에는 " + g[1] + " 목소리가 따로 없어 높낮이로 바꿨어요");
                    }
                    applyVoiceSettings(true);
                    previewVoice();
                }), ql);
            }
            box.addView(quick);

            TextView note = new TextView(a);
            note.setText("남성·여성 표시는 목소리 이름으로 짐작한 거예요. 고르면 바로 미리 들려드려요.");
            note.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
            note.setTextColor(a.color(R.color.on_surface_variant));
            note.setPadding(0, a.dp(8), 0, a.dp(4));
            box.addView(note);

            String saved = Prefs.ttsVoice(a.prefs);
            // id는 generateViewId(숫자를 직접 쓰면 lint 오류), 어느 목소리인지는 태그(순번, 기본 = -1)로
            RadioButton def = new RadioButton(a);
            def.setId(View.generateViewId());
            def.setTag(-1);
            def.setText("기본 목소리");
            voiceGroup.addView(def);
            int checkedId = def.getId();
            for (int i = 0; i < voices.size(); i++) {
                Voice vc = voices.get(i);
                RadioButton rb = new RadioButton(a);
                rb.setId(View.generateViewId());
                rb.setTag(i);
                String g = genderOf(vc);
                rb.setText("목소리 " + (i + 1) + (g.isEmpty() ? "" : " · " + g)
                        + (vc.isNetworkConnectionRequired() ? " · 인터넷 필요" : ""));
                voiceGroup.addView(rb);
                if (vc.getName().equals(saved)) checkedId = rb.getId();
            }
            voiceGroup.check(checkedId);
            voiceGroup.setOnCheckedChangeListener((group, id) -> {
                int idx = indexOf(group, id);
                if (id == View.NO_ID) return; // 선택 지움(-1)
                String name = idx >= 0 && idx < voices.size() ? voices.get(idx).getName() : "";
                a.prefs.edit().putString(Prefs.TTS_VOICE, name).apply();
                applyVoiceSettings(true);
                previewVoice();
            });
            box.addView(voiceGroup);
            if (voices.isEmpty()) {
                TextView none = new TextView(a);
                none.setText("이 음성 엔진에서 고를 수 있는 한국어 목소리가 없어요. 아래 '목소리 더 받기'를 눌러 보세요.");
                none.setTextColor(a.color(R.color.on_surface_variant));
                box.addView(none);
            }

            // 음성 엔진
            final List<TextToSpeech.EngineInfo> engines = tts.getEngines();
            if (engines != null && engines.size() > 1) {
                box.addView(settingLabel("음성 엔진"));
                RadioGroup eg = new RadioGroup(a);
                String curEngine = Prefs.ttsEngine(a.prefs);
                if (curEngine.isEmpty()) curEngine = tts.getDefaultEngine();
                for (int i = 0; i < engines.size(); i++) {
                    RadioButton rb = new RadioButton(a);
                    rb.setId(View.generateViewId());
                    rb.setTag(i);
                    rb.setText(engines.get(i).label);
                    eg.addView(rb);
                    if (engines.get(i).name.equals(curEngine)) eg.check(rb.getId());
                }
                box.addView(eg);
                eg.setOnCheckedChangeListener((group, id) -> {
                    int idx = indexOf(group, id);
                    if (idx < 0 || idx >= engines.size()) return; // 선택 지움(-1)·알 수 없는 id
                    String pkg = engines.get(idx).name;
                    a.prefs.edit().putString(Prefs.TTS_ENGINE, pkg).putString(Prefs.TTS_VOICE, "").apply();
                    if (tts != null) tts.shutdown();
                    tts = null;
                    ttsReady = false;
                    if (settingsDialog != null && settingsDialog.isShowing()) settingsDialog.dismiss();
                    a.toast("음성 엔진을 바꿨어요");
                    a.ui.postDelayed(this::showTtsSettings, 300);
                });
            }

            LinearLayout actions = new LinearLayout(a);
            actions.setOrientation(LinearLayout.HORIZONTAL);
            actions.setPadding(0, a.dp(14), 0, 0);
            actions.addView(chip("▶ 미리 듣기", v -> previewVoice()), ql);
            actions.addView(chip("목소리 더 받기", v -> {
                Intent i = new Intent(TextToSpeech.Engine.ACTION_INSTALL_TTS_DATA);
                String eng = Prefs.ttsEngine(a.prefs);
                if (!eng.isEmpty()) i.setPackage(eng);
                try {
                    a.startActivity(i);
                } catch (Exception e) {
                    a.toast("이 음성 엔진은 목소리 받기 화면이 없어요");
                }
            }), ql);
            box.addView(actions);

            if (settingsDialog != null && settingsDialog.isShowing()) settingsDialog.dismiss();
            AlertDialog dlg = new AlertDialog.Builder(a)
                    .setTitle("🔊 읽기 설정")
                    .setView(scroll)
                    .setPositiveButton("닫기", null)
                    .create();
            settingsDialog = dlg;
            dlg.setOnDismissListener(d -> {
                if (settingsDialog == dlg) settingsDialog = null;
                if (tts != null) tts.stop();
                if (wasReading && tts != null) {
                    applyVoiceSettings(true);
                    ttsResume();
                }
            });
            dlg.show();
        });
    }

    /** 라디오 버튼 id → 태그에 넣어 둔 순번 (없으면 -2) */
    private static int indexOf(android.widget.RadioGroup group, int id) {
        View v = id == View.NO_ID ? null : group.findViewById(id);
        Object t = v == null ? null : v.getTag();
        return t instanceof Integer ? (Integer) t : -2;
    }

    /** 태그 순번 → 라디오 버튼 id (없으면 View.NO_ID) */
    private static int idForTag(android.widget.RadioGroup group, int tagIndex) {
        for (int i = 0; i < group.getChildCount(); i++) {
            View child = group.getChildAt(i);
            Object t = child.getTag();
            if (t instanceof Integer && (Integer) t == tagIndex) return child.getId();
        }
        return View.NO_ID;
    }
}
