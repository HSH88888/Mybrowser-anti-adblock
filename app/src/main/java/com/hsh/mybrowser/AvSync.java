package com.hsh.mybrowser;

import android.app.Dialog;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.media.AudioAttributes;
import android.media.AudioDeviceCallback;
import android.media.AudioDeviceInfo;
import android.media.AudioManager;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.Switch;
import android.widget.TextView;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 🎧 싱크 조절: 블루투스 이어폰일 때 앱 안 웹뷰에서 소리와 영상이 어긋남(크롬 앱은 정상) → 사용자가 1ms 단위로 맞춤.
 * - 범위 -800ms ~ +500ms (1ms 단위, 2.0.76에 왼쪽만 -800까지 — 차 블루투스는 -500으로 모자랄 수 있음). **+ = 소리를 늦춤**(영상보다 소리가 빠를 때),
 *   **- = 소리를 앞당김 = 영상 프레임을 늦춤**(이어폰 지연으로 소리가 영상보다 뒤에 들릴 때, 블루투스 기본 -300).
 * - 값은 **지금 미디어 소리가 실제로 나가는 곳**마다 따로 (Prefs.AV_SYNC, JSON 맵). 블루투스는 기기마다(종류+이름),
 *   스피커·유선 등은 종류마다. 처음 보는 블루투스 기기는 **기본 -300ms**(A2DP 지연 경험값), 그 밖의 출력은 0.
 * - 출력 판단: 안드로이드 13+는 getAudioDevicesForAttributes(USAGE_MEDIA)의 첫 장치, 그 아래는 연결된 장치로 추정.
 *   장치 연결·해제(AudioDeviceCallback)·이어폰 빠짐(BECOMING_NOISY)·재생 시작·앱 돌아옴 때 다시 보고, 바뀌면 지금 페이지에 바로 보냄.
 * - 페이지 쪽은 assets/js/av_sync.js. 값이 0이면 페이지에 아무것도 안 넣음 (기존 사용자 영향 없음).
 * - 메뉴: 🎬 영상 → 🎧 싱크 조절 (BrowserMenu.M_AVSYNC) → 둥근 카드 창(1.0.91): 슬라이더 + [-10][-1][0][+1][+10] 칩.
 * - 2.0.81: 저장값·페이지 호출(음수/양수)은 그대로 두고 **화면에 보이는 말만** 부호 대신 방향으로 적는다 —
 *   ms < 0 "영상보다 음성을 300ms 앞서게", ms > 0 "영상보다 음성을 120ms 뒤로", 0 "영상과 음성 그대로 (0ms)".
 */
final class AvSync implements Feature {
    final MainActivity a;

    /** 조절 카드의 최대 폭 (폴드8 전면 커버에서도 좌우가 잘리지 않게 SheetUi.cardDialog에 넘김) */
    private static final float CARD_MAX_DP = 360f;

    AvSync(MainActivity a) {
        this.a = a;
    }

    // ------------------------------------------------------------------ 안드로이드 없이 도는 부분

    /** 출력 종류 판단·저장 키·맵 읽고 쓰기·안내 문구 (tests/AvSyncCheck.java). ※ 안드로이드 클래스 넣지 말 것 */
    static final class Pure {
        private Pure() {
        }

        static final int MIN = -800, MAX = 500, STEP = 1; // 1ms 단위 (2.0.76: 영상 늦추기 쪽만 -800까지)

        /** 처음 보는 블루투스 기기의 기본값: A2DP는 소리가 약 300ms 뒤로 밀림 → 영상 300ms 늦춤 (ms = -300) */
        static final int DEFAULT_BT = -300;

        /** 싱크 보정 사용 기본값 = 꺼짐 (켜야만 페이지에 손을 댐 — 기존 영상 재생에 전혀 개입하지 않게) */
        static final boolean ON_BY_DEFAULT = false;

        static final String LAST_BT = "_lastBt"; // 마지막으로 맞춘 블루투스 값 (처음 보는 기기에 '참고'로만 보여 줌)

        // AudioDeviceInfo.TYPE_* 값 (안드로이드 클래스를 안 읽으려고 숫자로)
        static final int SPEAKER = 2, WIRED_HEADSET = 3, WIRED_HEADPHONES = 4, SCO = 7, A2DP = 8, HDMI = 9,
                USB_DEVICE = 11, USB_ACCESSORY = 12, LINE_ANALOG = 5, USB_HEADSET = 22, HEARING_AID = 23,
                BLE_HEADSET = 26, BLE_SPEAKER = 27, BLE_BROADCAST = 30;

        static boolean isBluetooth(int type) {
            return type == A2DP || type == SCO || type == HEARING_AID || type == BLE_HEADSET
                    || type == BLE_SPEAKER || type == BLE_BROADCAST;
        }

        /** 저장 키: 블루투스는 기기마다 "bt:종류:이름", 그 밖은 종류마다 */
        static String key(int type, String name) {
            if (isBluetooth(type)) {
                String n = name == null ? "" : name.trim();
                return "bt:" + type + ":" + (n.isEmpty() ? "?" : n);
            }
            if (type == WIRED_HEADSET || type == WIRED_HEADPHONES || type == LINE_ANALOG) return "wired";
            if (type == USB_HEADSET || type == USB_DEVICE || type == USB_ACCESSORY) return "usb";
            if (type == HDMI) return "hdmi";
            if (type == SPEAKER) return "speaker";
            return "other:" + type;
        }

        /** 블루투스(기기별) 저장 키인지 — 기본값이 -300인 쪽 */
        static boolean isBtKey(String key) {
            return key != null && key.startsWith("bt:");
        }

        /** 사람이 읽는 이름: "Galaxy Buds3 Pro (블루투스)", "폰 스피커" … */
        static String label(int type, String name) {
            if (isBluetooth(type)) {
                String n = name == null || name.trim().isEmpty() ? "블루투스 기기" : name.trim();
                return n + " (블루투스)";
            }
            switch (key(type, name)) {
                case "wired": return "유선 이어폰";
                case "usb": return "USB 오디오";
                case "hdmi": return "HDMI";
                case "speaker": return "폰 스피커";
                default: return "그 밖의 출력";
            }
        }

        /** -800 ~ +500, 1ms 그대로 (반올림 없음) */
        static int clamp(int ms) {
            if (ms < MIN) return MIN;
            if (ms > MAX) return MAX;
            return ms;
        }

        /**
         * 이 출력의 값. **저장한 값(0 포함)이 있으면 그 값**, 없으면 블루투스는 기본 -300, 그 밖은 0
         * (처음 보는 블루투스 기기에서도 손대지 않고 바로 맞는 경우가 많게 — 사용자가 저장하면 그 값이 우선)
         */
        static int valueFor(Map<String, Integer> m, String key) {
            if (key == null) return 0;
            Integer v = m == null ? null : m.get(key);
            if (v != null) return clamp(v);
            return isBtKey(key) ? DEFAULT_BT : 0;
        }

        /** 이 출력 값만 바꾼 새 맵 (다른 출력 값은 그대로). 블루투스면 '마지막 블루투스 값'도 */
        static Map<String, Integer> withValue(Map<String, Integer> m, String key, int ms) {
            Map<String, Integer> r = new LinkedHashMap<>();
            if (m != null) r.putAll(m);
            r.put(key, clamp(ms));
            if (isBtKey(key)) r.put(LAST_BT, clamp(ms));
            return r;
        }

        /** {"키":숫자,...} 읽기. 망가졌으면 빈 맵 */
        static Map<String, Integer> parse(String s) {
            Map<String, Integer> m = new LinkedHashMap<>();
            if (s == null) return m;
            s = s.trim();
            if (!s.startsWith("{") || !s.endsWith("}")) return m;
            int i = 1, n = s.length() - 1;
            try {
                while (i < n) {
                    while (i < n && (s.charAt(i) == ' ' || s.charAt(i) == ',')) i++;
                    if (i >= n) break;
                    if (s.charAt(i) != '"') return new LinkedHashMap<>();
                    StringBuilder k = new StringBuilder();
                    i++;
                    while (i < n && s.charAt(i) != '"') {
                        char c = s.charAt(i++);
                        if (c == '\\' && i < n) c = s.charAt(i++);
                        k.append(c);
                    }
                    i++; // 닫는 따옴표
                    while (i < n && s.charAt(i) == ' ') i++;
                    if (i >= n || s.charAt(i) != ':') return new LinkedHashMap<>();
                    i++;
                    int st = i;
                    while (i < n && s.charAt(i) != ',') i++;
                    m.put(k.toString(), clamp(Integer.parseInt(s.substring(st, i).trim())));
                }
            } catch (RuntimeException e) {
                return new LinkedHashMap<>();
            }
            return m;
        }

        static String format(Map<String, Integer> m) {
            StringBuilder b = new StringBuilder("{");
            for (Map.Entry<String, Integer> e : m.entrySet()) {
                if (b.length() > 1) b.append(',');
                b.append('"').append(e.getKey().replace("\\", "\\\\").replace("\"", "\\\"")).append("\":").append(e.getValue());
            }
            return b.append('}').toString();
        }

        /** 조절 창의 방향 안내 문구 — 부호 대신 "영상보다 음성을 앞서게/뒤로" (2.0.81, 값 자체는 그대로) */
        static String describe(int ms) {
            if (ms < 0) return "영상보다 음성을 " + Math.abs(ms) + "ms 앞서게";
            if (ms == 0) return "영상과 음성 그대로 (0ms)";
            return "영상보다 음성을 " + ms + "ms 뒤로";
        }

        /** 저장할 때 알려 주는 짧은 말 */
        static String summary(int ms) {
            if (ms < 0) return "음성 " + Math.abs(ms) + "ms 앞섬";
            if (ms == 0) return "보정 안 함";
            return "음성 " + ms + "ms 뒤로";
        }

        /** 바둑판 칸 아래 작은 글씨 — 더 짧게(부호 없음): "300ms 앞섬" · "보정 안 함" · "120ms 뒤로" */
        static String shortLabel(int ms) {
            if (ms < 0) return Math.abs(ms) + "ms 앞섬";
            if (ms == 0) return "보정 안 함";
            return ms + "ms 뒤로";
        }

        /** 페이지에 실제로 넣을 값 — **꺼져 있으면 0**(아무것도 안 함, 원본 영상 그대로) */
        static int applied(boolean on, int ms) {
            return on ? clamp(ms) : 0;
        }

        /** 메뉴 줄 제목: 꺼짐 / 켜짐(출력: 값) — 한눈에 보이게, 부호 대신 말로 (2.0.81) */
        static String menuTitle(boolean on, String label, int ms) {
            if (!on) return "🎧 싱크 조절 (꺼짐)";
            return "🎧 싱크 조절 (" + label + ": " + summary(ms) + ")";
        }
    }

    // ------------------------------------------------------------------ 지금 출력

    private AudioManager am;
    private AudioDeviceCallback devCb;
    private BroadcastReceiver noisy;
    private final Handler ui = new Handler(Looper.getMainLooper());
    private int outType = Pure.SPEAKER;
    private String outName = "";
    private int sent = 0;          // 지금 페이지에 보낸 값
    private Integer editing = null; // 조절 창에서 고치는 중인 값 (저장 전, 바로 써 보기)
    private Dialog dlg;            // 열려 있는 조절 카드 (폴드를 펴고 접으면 폭을 다시 잡음)

    private AudioManager am() {
        if (am == null) am = (AudioManager) a.getSystemService(Context.AUDIO_SERVICE);
        return am;
    }

    /** 미디어 소리가 지금 나가는 장치를 다시 봄 */
    private void readOutput() {
        AudioManager m = am();
        if (m == null) return;
        AudioDeviceInfo d = null;
        try {
            if (Build.VERSION.SDK_INT >= 33) {
                List<AudioDeviceInfo> ds = m.getAudioDevicesForAttributes(
                        new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).build());
                if (ds != null && !ds.isEmpty()) d = ds.get(0);
            }
        } catch (Exception ignored) {
        }
        try {
            if (d == null) d = guessOutput(m.getDevices(AudioManager.GET_DEVICES_OUTPUTS));
        } catch (Exception ignored) {
        }
        if (d != null) {
            outType = d.getType();
            CharSequence pn = d.getProductName();
            outName = pn == null ? "" : pn.toString();
        } else {
            outType = Pure.SPEAKER;
            outName = "";
        }
    }

    /** 안드로이드 12 이하: 연결된 장치로 추정 (블루투스 > 유선·USB > 스피커 — 안드로이드가 미디어를 보내는 보통 순서) */
    private static AudioDeviceInfo guessOutput(AudioDeviceInfo[] ds) {
        if (ds == null) return null;
        AudioDeviceInfo best = null;
        int bestRank = -1;
        for (AudioDeviceInfo d : ds) {
            int t = d.getType(), r;
            if (t == Pure.A2DP || t == Pure.BLE_HEADSET || t == Pure.BLE_SPEAKER || t == Pure.HEARING_AID) r = 3;
            else if (t == Pure.WIRED_HEADSET || t == Pure.WIRED_HEADPHONES || t == Pure.USB_HEADSET) r = 2;
            else if (t == Pure.SPEAKER) r = 1;
            else r = 0;
            if (r > bestRank) {
                bestRank = r;
                best = d;
            }
        }
        return best;
    }

    String outKey() {
        return Pure.key(outType, outName);
    }

    String outLabel() {
        return Pure.label(outType, outName);
    }

    private Map<String, Integer> saved() {
        return Pure.parse(a.prefs.getString(Prefs.AV_SYNC, null));
    }

    /** 지금 출력에 저장된(또는 조절 창에서 고치는 중인) 값 — 스위치가 꺼져 있어도 보여 주려고 */
    int stored() {
        return editing != null ? editing : Pure.valueFor(saved(), outKey());
    }

    /** 싱크 보정 사용 (기본 꺼짐) */
    boolean enabled() {
        return a.prefs.getBoolean(Prefs.AV_SYNC_ON, Pure.ON_BY_DEFAULT);
    }

    /** 페이지에 넣을 값 — 꺼져 있으면 0(아무 스크립트도 안 넣음) */
    int current() {
        return Pure.applied(enabled(), stored());
    }

    /** 출력이 바뀌었을 수 있음 → 다시 보고, 값이 달라졌으면 지금 페이지에 바로 */
    void refresh() {
        readOutput();
        push(current());
    }

    /** 페이지에 넣을 코드 (음수도 그대로 전달 — 1.0.90까지는 ms > 0일 때만 보내 음수가 안 먹었음) */
    private static String pageJs(int ms) {
        if (ms == 0) return "if(window.__mybAvSync)__mybAvSync(0);";
        // 드래그로 값이 자주 바뀌므로 스크립트는 처음 한 번만 넣는다 (av_sync.js는 두 번 넣어도 하나만 돎)
        // 2.0.75: 공유 소리 통로를 먼저 (두 번 넣어도 하나만 돎)
        return "if(!window.__mybAvSync){" + Js.AUDIO_HUB + Js.AV_SYNC + "}__mybAvSync(" + ms + ");";
    }

    private void push(int ms) {
        if (a.web == null || MainActivity.isHome(a.currentUrl)) return;
        if (ms == sent) return;
        sent = ms;
        a.web.evaluateJavascript(pageJs(ms), null);
        // 2.0.78: 영상 늦추기(음수)가 켜지면 위치 조절을 원래대로 — 캔버스와 겹쳐 오작동하던 것 (사용자 요청 1번)
        if (VideoControls.Pure.posBlocked(ms)) a.video.resetPosForSync();
    }

    private void listen() {
        if (devCb != null || am() == null) return;
        try {
            devCb = new AudioDeviceCallback() {
                @Override
                public void onAudioDevicesAdded(AudioDeviceInfo[] added) {
                    refreshSoon();
                }

                @Override
                public void onAudioDevicesRemoved(AudioDeviceInfo[] removed) {
                    refreshSoon();
                }
            };
            am.registerAudioDeviceCallback(devCb, ui);
            noisy = new BroadcastReceiver() {
                @Override
                public void onReceive(Context c, Intent i) {
                    refreshSoon(); // 이어폰이 빠짐 → 곧 스피커로
                }
            };
            IntentFilter f = new IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY);
            if (Build.VERSION.SDK_INT >= 33) a.registerReceiver(noisy, f, Context.RECEIVER_NOT_EXPORTED);
            else a.registerReceiver(noisy, f);
        } catch (Exception ignored) {
        }
    }

    /** 장치가 바뀐 직후엔 라우팅이 아직 안 바뀌었을 수 있어 조금 뒤에도 한 번 더 */
    private void refreshSoon() {
        refresh();
        ui.postDelayed(this::refresh, 400);
        ui.postDelayed(this::refresh, 1500);
    }

    // ------------------------------------------------------------------ 알림 (Feature)

    @Override
    public void onResume() {
        listen();
        refresh();
    }

    @Override
    public void onPageStarted(String url) {
        sent = 0; // 새 페이지 = 아직 아무것도 안 넣음
    }

    @Override
    public String pageScript(String url) {
        if (MainActivity.isHome(url)) return "";
        readOutput();
        int ms = current();
        sent = ms;
        return ms != 0 ? Js.AUDIO_HUB + Js.AV_SYNC + "__mybAvSync(" + ms + ");" : "";   // 2.0.75: 통로 먼저
    }

    /** 재생이 시작될 때 출력을 다시 봄 (미디어 패널에서 출력을 바꾼 경우 등) */
    @Override
    public void onMediaState(boolean playing) {
        if (playing) refresh();
    }

    /** 폴드를 펴고 접으면 카드 폭을 다시 (화면을 다시 만들지 않으므로) */
    @Override
    public void onScreenChanged() {
        if (dlg != null && dlg.isShowing()) SheetUi.relayout(dlg, a, CARD_MAX_DP);
    }

    @Override
    public void onDestroy() {
        if (dlg != null && dlg.isShowing()) dlg.dismiss();
        dlg = null;
        if (am != null && devCb != null) {
            try {
                am.unregisterAudioDeviceCallback(devCb);
            } catch (Exception ignored) {
            }
        }
        if (noisy != null) {
            try {
                a.unregisterReceiver(noisy);
            } catch (Exception ignored) {
            }
        }
        devCb = null;
        noisy = null;
        ui.removeCallbacksAndMessages(null);
    }

    // ------------------------------------------------------------------ 메뉴·조절 창

    /** 바둑판 칸 아래 작은 글씨 — 켜져 있으면 "300ms 앞섬"·"120ms 뒤로", 꺼져 있으면 없음 (2.0.65, 2.0.81 부호 없이) */
    String shortValue() {
        if (!enabled()) return null;
        readOutput();
        return Pure.shortLabel(Pure.valueFor(saved(), outKey()));
    }

    String menuTitle() {
        readOutput();
        return Pure.menuTitle(enabled(), outLabel(), Pure.valueFor(saved(), outKey()));
    }

    /** 조절 칩 ([-10] [-1] [0] [+1] [+10]) — 터치로도 정확히 1ms씩 */
    private TextView chip(String text, View.OnClickListener click) {
        TextView c = new TextView(a);
        c.setText(text);
        c.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        c.setTypeface(c.getTypeface(), Typeface.BOLD);
        c.setTextColor(a.color(R.color.on_surface));
        c.setGravity(Gravity.CENTER);
        c.setSingleLine(true);
        c.setBackground(SheetUi.round(a, a.color(R.color.surface_variant), 12));
        c.setOnClickListener(click);
        return c;
    }

    void showDialog() {
        readOutput();
        final String key = outKey();
        final String label = outLabel();
        final Map<String, Integer> orig = saved();
        final boolean fresh = !orig.containsKey(key); // 이 출력 값이 아직 없음 (블루투스면 기본 -300)
        final int start = Pure.valueFor(orig, key);
        final boolean[] on = {enabled()};             // 싱크 보정 사용 (기본 꺼짐)
        editing = start;

        LinearLayout card = SheetUi.card(a, 24);
        card.addView(SheetUi.heading(a, "🎧 싱크 조절", 17));

        TextView out = new TextView(a);
        out.setText("지금 출력: " + label + " — 이 출력 값만 바뀌어요");
        out.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        out.setTextColor(a.color(R.color.on_surface_variant));
        out.setLineSpacing(a.dp(2), 1f);
        LinearLayout.LayoutParams olp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        olp.topMargin = a.dp(5);
        card.addView(out, olp);

        TextView hint = new TextView(a);
        StringBuilder h = new StringBuilder(
                "영상을 보면서 맞추세요. 음성이 영상보다 앞서면 왼쪽(음성을 앞서게), 뒤에 있으면 오른쪽(음성을 뒤로).");
        if (fresh && Pure.isBtKey(key)) {
            h.append("\n처음 쓰는 블루투스 기기라 기본으로 영상보다 음성을 ")
                    .append(Math.abs(Pure.DEFAULT_BT)).append("ms 앞서게 해 둬요.");
        } else if (fresh) {
            h.append("\n이 출력은 영상과 음성 그대로(0ms)로 시작해요.");
        } else if (Pure.isBtKey(key)) {
            Integer last = orig.get(Pure.LAST_BT);
            if (last != null && last != 0 && last != start) {
                h.append("\n참고: 다른 블루투스 기기에서 맞춘 값 — ").append(Pure.summary(last));
            }
        }
        hint.setText(h.toString());
        hint.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        hint.setTextColor(a.color(R.color.on_surface_variant));
        hint.setLineSpacing(a.dp(3), 1f);
        LinearLayout.LayoutParams hlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        hlp.topMargin = a.dp(6);
        card.addView(hint, hlp);

        final TextView val = new TextView(a);
        val.setTextSize(TypedValue.COMPLEX_UNIT_SP, 18);
        val.setTypeface(val.getTypeface(), Typeface.BOLD);
        val.setTextColor(a.color(R.color.on_surface));
        val.setGravity(Gravity.CENTER);
        val.setText(Pure.describe(start));
        LinearLayout.LayoutParams vlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        vlp.topMargin = a.dp(14);
        card.addView(val, vlp);

        final SeekBar bar = new SeekBar(a);
        bar.setMax(Pure.MAX - Pure.MIN);           // 1300 (= -800 ~ +500, 1ms 단위)
        ColorStateList tint = ColorStateList.valueOf(a.accent());
        bar.setProgressTintList(tint);
        bar.setThumbTintList(tint);
        bar.setProgress(start - Pure.MIN);
        bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar sb, int p, boolean fromUser) {
                editing = Pure.MIN + p;
                val.setText(Pure.describe(editing));
                push(on[0] ? editing : 0); // 꺼져 있으면 페이지에 아무것도 안 넣음
            }

            @Override
            public void onStartTrackingTouch(SeekBar sb) {
            }

            @Override
            public void onStopTrackingTouch(SeekBar sb) {
            }
        });
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, a.dp(40));
        blp.topMargin = a.dp(4);
        card.addView(bar, blp);

        // 2.0.81: 슬라이더 양쪽 끝의 뜻 — 부호가 헷갈리지 않게 글로 (막대·칩은 그대로)
        LinearLayout ends = new LinearLayout(a);
        ends.setOrientation(LinearLayout.HORIZONTAL);
        TextView endLeft = new TextView(a);
        endLeft.setText("◀ 음성 앞서게");
        endLeft.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
        endLeft.setTextColor(a.color(R.color.on_surface_variant));
        endLeft.setGravity(Gravity.START);
        ends.addView(endLeft, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView endRight = new TextView(a);
        endRight.setText("음성 뒤로 ▶");
        endRight.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
        endRight.setTextColor(a.color(R.color.on_surface_variant));
        endRight.setGravity(Gravity.END);
        ends.addView(endRight, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        LinearLayout.LayoutParams elp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        card.addView(ends, elp);

        // 칩·슬라이더가 같은 값을 보게 (칩을 누르면 슬라이더도 따라옴)
        final Runnable sync = () -> {
            int v = editing == null ? start : editing;
            val.setText(Pure.describe(v));
            int p = v - Pure.MIN;
            if (bar.getProgress() != p) bar.setProgress(p);
        };

        LinearLayout chips = new LinearLayout(a);
        chips.setOrientation(LinearLayout.HORIZONTAL);
        String[] labels = {"-10", "-1", "0", "+1", "+10"};
        int[] deltas = {-10, -1, 0, 1, 10};
        for (int i = 0; i < labels.length; i++) {
            final int d = deltas[i];
            TextView c = chip(labels[i], v -> {
                int base = editing == null ? start : editing;
                editing = Pure.clamp(d == 0 ? 0 : base + d); // 1ms 단위 그대로
                sync.run();
                push(on[0] ? editing : 0);
            });
            LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(0, a.dp(40), 1f);
            clp.leftMargin = i == 0 ? 0 : a.dp(3);
            clp.rightMargin = i == labels.length - 1 ? 0 : a.dp(3);
            chips.addView(c, clp);
        }
        LinearLayout.LayoutParams cl = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        cl.topMargin = a.dp(6);
        card.addView(chips, cl);

        // 맨 위(제목 아래)에 "싱크 보정 사용" ON/OFF — 기본 꺼짐. 끄면 바로 원본 영상으로
        final TextView[] chipViews = new TextView[chips.getChildCount()];
        for (int i = 0; i < chipViews.length; i++) chipViews[i] = (TextView) chips.getChildAt(i);
        LinearLayout swRow = new LinearLayout(a);
        swRow.setOrientation(LinearLayout.HORIZONTAL);
        swRow.setGravity(Gravity.CENTER_VERTICAL);
        swRow.setMinimumHeight(a.dp(44));
        swRow.setPadding(0, a.dp(2), 0, a.dp(2));
        TextView swLabel = new TextView(a);
        swLabel.setText("싱크 보정 사용");
        swLabel.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14.5f);
        swLabel.setTypeface(swLabel.getTypeface(), Typeface.BOLD);
        swLabel.setTextColor(a.color(R.color.on_surface));
        swRow.addView(swLabel, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        final Switch sw = SheetUi.toggle(a, on[0]);
        swRow.addView(sw, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        slp.topMargin = a.dp(2);
        card.addView(swRow, 1, slp);

        final TextView note = new TextView(a);
        note.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        note.setTextColor(a.color(R.color.on_surface_variant));
        note.setLineSpacing(a.dp(2), 1f);
        LinearLayout.LayoutParams nlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        nlp.topMargin = a.dp(2);
        card.addView(note, 2, nlp);

        final Runnable paint = () -> {
            boolean v = on[0];
            sw.setChecked(v);
            bar.setEnabled(v);
            val.setAlpha(v ? 1f : 0.5f);
            for (TextView c : chipViews) {
                c.setEnabled(v);
                c.setAlpha(v ? 1f : 0.4f);
            }
            note.setText(v
                    ? "켜짐: 이 출력에 아래 값을 적용해요."
                    : "꺼짐: 영상에 아무것도 넣지 않아요(원본 그대로). 켜면 아래에서 맞춘 값이 바로 적용돼요.");
        };
        swRow.setOnClickListener(v -> {
            on[0] = !on[0];
            a.prefs.edit().putBoolean(Prefs.AV_SYNC_ON, on[0]).apply(); // 스위치는 바로 저장(켜면 즉시 적용)
            paint.run();
            push(on[0] ? stored() : 0);
        });
        paint.run();

        final Dialog[] holder = new Dialog[1];
        LinearLayout row = SheetUi.buttons(a, "닫기", v -> {
            if (holder[0] != null) holder[0].dismiss();
        }, "저장", a.accent(), a.onAccent(), v -> {
            int v2 = editing != null ? editing : start;
            // 이 출력 값만 바꿈 (다른 출력 값은 그대로) — 창을 연 때의 출력 기준
            a.prefs.edit().putString(Prefs.AV_SYNC, Pure.format(Pure.withValue(saved(), key, v2))).apply();
            a.toast("🎧 " + label + ": " + Pure.summary(v2));
            if (holder[0] != null) holder[0].dismiss();
        });
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        rlp.topMargin = a.dp(16);
        card.addView(row, rlp);

        Dialog d = SheetUi.cardDialog(a, card, CARD_MAX_DP);
        holder[0] = d;
        dlg = d;
        d.setOnDismissListener(x -> {
            editing = null; // 저장 안 했으면 원래 값으로
            dlg = null;
            refresh();
        });
        d.show();
    }
}
