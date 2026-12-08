package com.instinct.egytrains;

import android.app.Activity;
import android.app.AlertDialog;
import android.graphics.Color;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.ArrayAdapter;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** The four tab screens. Every number shown is computed from the timetable we ship. */
public class Tabs {

    public interface Nav {
        void openSearch();
        void openSettings();
        void refreshTabs();
    }

    private static final int PAGE = 60;

    // ---------------- home ----------------

    public static View home(final Activity a, final Store store, final TrainRepo repo, final Nav nav) {
        ScrollView sc = new ScrollView(a);
        final LinearLayout col = new LinearLayout(a);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(Ui.dp(a, 16), Ui.dp(a, 8), Ui.dp(a, 16), Ui.dp(a, 24));
        sc.addView(col);

        LinearLayout card = new LinearLayout(a);
        card.setOrientation(LinearLayout.HORIZONTAL);
        card.setGravity(Gravity.CENTER_VERTICAL);
        card.setBackground(Ui.rounded(a, Color.WHITE, Ui.BORDER, 20));
        card.setPadding(Ui.dp(a, 16), Ui.dp(a, 16), Ui.dp(a, 16), Ui.dp(a, 16));
        card.setOnClickListener(v -> nav.openSearch());

        LinearLayout texts = new LinearLayout(a);
        texts.setOrientation(LinearLayout.VERTICAL);
        TextView title = Ui.text(a, "إلى أين ستذهب اليوم؟", 19, Ui.NAVY, true);
        TextView sub = Ui.text(a, "ابحث عن المحطات، القطارات، والمسارات", 12, Ui.MUTED, false);
        sub.setPadding(0, Ui.dp(a, 5), 0, 0);
        texts.addView(title);
        texts.addView(sub);
        card.addView(texts, new LinearLayout.LayoutParams(0, -2, 1f));

        TextView go = Ui.text(a, "🔍", 18, Color.WHITE, true);
        go.setGravity(Gravity.CENTER);
        go.setBackground(Ui.rounded(a, Ui.ACCENT, 0, 14));
        go.setPadding(Ui.dp(a, 14), Ui.dp(a, 10), Ui.dp(a, 14), Ui.dp(a, 10));
        go.setOnClickListener(v -> nav.openSearch());
        card.addView(go);

        col.addView(card);

        LinearLayout head = new LinearLayout(a);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        head.setPadding(0, Ui.dp(a, 18), 0, Ui.dp(a, 4));
        TextView h = Ui.text(a, "آخر ما شاهدته", 15, Ui.NAVY, true);
        head.addView(h, new LinearLayout.LayoutParams(0, -2, 1f));
        final TextView clear = Ui.text(a, "مسح الكل", 12, Ui.ACCENT, true);
        clear.setPadding(Ui.dp(a, 8), Ui.dp(a, 4), Ui.dp(a, 8), Ui.dp(a, 4));
        clear.setOnClickListener(v -> new AlertDialog.Builder(a)
                .setTitle("مسح آخر ما شاهدته")
                .setMessage("هيتشال سجل القطارات اللي شفتها من التطبيق.")
                .setNegativeButton("إلغاء", null)
                .setPositiveButton("امسح", (d, w) -> {
                    store.clearViewed();
                    nav.refreshTabs();
                })
                .show());
        head.addView(clear);
        col.addView(head);

        col.addView(Ui.tableHeader(a));

        List<String[]> viewed = store.viewed(8);
        if (viewed.isEmpty()) {
            TextView empty = Ui.text(a, "لسه ما شفتش أي قطار. افتح تبويب القطارات واختار قطار لعرض محطاته.", 12, Ui.MUTED, false);
            empty.setPadding(Ui.dp(a, 6), Ui.dp(a, 14), Ui.dp(a, 6), 0);
            col.addView(empty);
            return sc;
        }
        List<TrainRepo.TrainInfo> shown = new ArrayList<>();
        List<String> ids = new ArrayList<>();
        for (String[] v : viewed) {
            TrainRepo.TrainInfo t = repo.byName(v[0]);
            if (t != null) {
                shown.add(t);
                ids.add(t.fromId);
                ids.add(t.toId);
            }
        }
        final Map<String, String> names = store.stationLabels(ids);
        for (TrainRepo.TrainInfo t : shown) {
            col.addView(Ui.trainRow(a, t, name(names, t.fromId), name(names, t.toId), t.dep, t.arr,
                    v -> showTrain(a, store, t, names)));
        }
        return sc;
    }

    // ---------------- stations ----------------

    public static class StationsTab {
        private final Activity a;
        private final Store store;
        private final TrainRepo repo;
        private String fromId, toId, typeKey;
        private final LinearLayout col;
        private final LinearLayout chips;
        private final LinearLayout list;
        private final TextView line;
        private final Button fromBtn, toBtn;

        public StationsTab(Activity a, Store store, TrainRepo repo) {
            this.a = a;
            this.store = store;
            this.repo = repo;
            ScrollView sc = new ScrollView(a);
            col = new LinearLayout(a);
            col.setOrientation(LinearLayout.VERTICAL);
            col.setPadding(Ui.dp(a, 16), Ui.dp(a, 8), Ui.dp(a, 16), Ui.dp(a, 24));
            sc.addView(col);
            root = sc;

            fromBtn = stationButton("من محطة؟");
            fromBtn.setOnClickListener(v -> pick(true));
            toBtn = stationButton("إلى محطة (اختياري)");
            toBtn.setOnClickListener(v -> pick(false));
            col.addView(fromBtn);

            TextView swap = Ui.text(a, "⇅", 16, Ui.ACCENT, true);
            swap.setGravity(Gravity.CENTER);
            swap.setBackground(Ui.rounded(a, Color.WHITE, Ui.BORDER, 20));
            swap.setPadding(Ui.dp(a, 10), Ui.dp(a, 4), Ui.dp(a, 10), Ui.dp(a, 4));
            LinearLayout swapRow = new LinearLayout(a);
            swapRow.setGravity(Gravity.CENTER);
            swapRow.setPadding(0, Ui.dp(a, 6), 0, Ui.dp(a, 6));
            swapRow.addView(swap);
            swap.setOnClickListener(v -> {
                String t = fromId;
                fromId = toId;
                toId = t;
                render();
            });
            col.addView(swapRow);
            col.addView(toBtn);

            HorizontalScrollView hs = new HorizontalScrollView(a);
            chips = new LinearLayout(a);
            chips.setOrientation(LinearLayout.HORIZONTAL);
            hs.addView(chips);
            col.addView(hs, new LinearLayout.LayoutParams(-1, -2));

            line = Ui.text(a, "", 13, Ui.ACCENT, true);
            line.setPadding(Ui.dp(a, 4), Ui.dp(a, 6), Ui.dp(a, 4), 0);
            col.addView(line);

            col.addView(Ui.tableHeader(a));
            list = new LinearLayout(a);
            list.setOrientation(LinearLayout.VERTICAL);
            col.addView(list);
            render();
        }

        private final View root;

        public View view() { return root; }

        private Button stationButton(String text) {
            Button b = new Button(a);
            b.setText(text);
            b.setAllCaps(false);
            b.setTextSize(15);
            b.setTextColor(Ui.NAVY);
            b.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
            b.setGravity(Gravity.CENTER_VERTICAL | Gravity.RIGHT);
            b.setBackground(Ui.rounded(a, Color.WHITE, Ui.BORDER, 16));
            b.setPadding(Ui.dp(a, 16), Ui.dp(a, 10), Ui.dp(a, 16), Ui.dp(a, 10));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
            lp.setMargins(0, Ui.dp(a, 4), 0, Ui.dp(a, 4));
            b.setLayoutParams(lp);
            return b;
        }

        private String labelOf(String id) {
            Map<String, String> m = store.stationLabels(java.util.Collections.singletonList(id));
            String n = m.get(id);
            return n == null ? id : n;
        }

        private void pick(final boolean isFrom) {
            final List<Store.Station> all = store.allStations();
            final LinearLayout box = new LinearLayout(a);
            box.setOrientation(LinearLayout.VERTICAL);
            box.setPadding(Ui.dp(a, 12), Ui.dp(a, 8), Ui.dp(a, 12), 0);
            final EditText search = new EditText(a);
            search.setHint("ابحث عن محطة");
            box.addView(search);
            final ListView lv = new ListView(a);
            final List<String> labels = new ArrayList<>();
            for (Store.Station s : all) labels.add(s.label());
            final ArrayAdapter<String> ad = new ArrayAdapter<>(a, android.R.layout.simple_list_item_1, labels);
            lv.setAdapter(ad);
            box.addView(lv, new LinearLayout.LayoutParams(-1, Ui.dp(a, 320)));
            final AlertDialog dlg = new AlertDialog.Builder(a).setTitle("اختر المحطة").setView(box)
                    .setNegativeButton("إلغاء", null).create();
            lv.setOnItemClickListener((p, v, pos, id) -> {
                Store.Station s = all.get(pos);
                if (isFrom) {
                    fromId = s.id;
                    fromBtn.setText(s.label());
                } else {
                    toId = s.id;
                    toBtn.setText(s.label());
                }
                typeKey = null;
                dlg.dismiss();
                render();
            });
            search.addTextChangedListener(new TextWatcher() {
                @Override public void beforeTextChanged(CharSequence s, int a1, int b1, int c1) { }
                @Override public void onTextChanged(CharSequence s, int a1, int b1, int c1) { }
                @Override public void afterTextChanged(Editable s) {
                    final String q = s.toString().trim();
                    List<Store.Station> filtered = store.stations(q);
                    labels.clear();
                    all.clear();
                    all.addAll(filtered);
                    for (Store.Station st : filtered) labels.add(st.label());
                    ad.notifyDataSetChanged();
                }
            });
            dlg.show();
        }

        private void render() {
            fromBtn.setText(fromId == null ? "من محطة؟" : labelOf(fromId));
            toBtn.setText(toId == null ? "إلى محطة (اختياري)" : labelOf(toId));
            chips.removeAllViews();
            list.removeAllViews();
            if (fromId == null) {
                line.setText("اختار محطة القيام عشان تشوف القطارات اللي بتقوم منها.");
                return;
            }
            List<TrainRepo.TrainInfo> base = toId == null ? repo.departing(fromId) : repo.between(fromId, toId);
            Map<String, Integer> counts = repo.typeCounts(base);
            if (counts.size() > 1) {
                for (Map.Entry<String, Integer> e : counts.entrySet()) {
                    final String k = e.getKey();
                    chips.addView(Ui.chip(a, k, e.getValue(), k.equals(typeKey), v -> {
                        typeKey = k.equals(typeKey) ? null : k;
                        render();
                    }));
                }
            }
            List<TrainRepo.TrainInfo> shown = typeKey == null ? base : repo.filter(base, null, typeKey);
            String stName = labelOf(fromId);
            line.setText(stName + ": " + shown.size() + " قطار يومي");
            if (shown.isEmpty()) {
                TextView empty = Ui.text(a, "مفيش قطارات من المحطة دي للاتجاه ده في الجدول اللي عندنا.", 12, Ui.MUTED, false);
                empty.setPadding(Ui.dp(a, 6), Ui.dp(a, 14), Ui.dp(a, 6), 0);
                list.addView(empty);
                return;
            }
            List<String> ids = new ArrayList<>();
            for (TrainRepo.TrainInfo t : shown) {
                ids.add(t.fromId);
                ids.add(t.toId);
            }
            final Map<String, String> names = store.stationLabels(ids);
            final List<TrainRepo.TrainInfo> page = shown;
            fill(page);
        }

        private void fill(final List<TrainRepo.TrainInfo> shown) {
            list.removeAllViews();
            final int[] shownCount = {0};
            final Map<String, String> names = store.stationLabels(idsOf(shown));
            final Runnable[] more = new Runnable[1];
            more[0] = () -> {
                int end = Math.min(shown.size(), shownCount[0] + PAGE);
                for (int i = shownCount[0]; i < end; i++) {
                    final TrainRepo.TrainInfo t = shown.get(i);
                    int dep = repo.depAt(t, fromId) >= 0 ? repo.depAt(t, fromId) : t.dep;
                    int arr = toId != null && repo.arrAt(t, toId) >= 0 ? repo.arrAt(t, toId) : t.arr;
                    String toName = toId != null ? name(names, toId) : name(names, t.toId);
                    list.addView(Ui.trainRow(a, t, name(names, fromId), toName, dep, arr,
                            v -> showTrain(a, store, t, names)));
                }
                shownCount[0] = end;
                if (end < shown.size()) {
                    Button b = new Button(a);
                    b.setText("عرض المزيد (" + (shown.size() - end) + ")");
                    b.setAllCaps(false);
                    b.setTextColor(Ui.ACCENT);
                    b.setBackgroundColor(Color.TRANSPARENT);
                    b.setOnClickListener(v -> {
                        list.removeView(b);
                        more[0].run();
                    });
                    list.addView(b);
                }
            };
            more[0].run();
        }
    }

    // ---------------- trains ----------------

    public static class TrainsTab {
        private final Activity a;
        private final Store store;
        private final TrainRepo repo;
        private String typeKey;
        private String query = "";
        private final LinearLayout chips;
        private final LinearLayout list;
        private final EditText search;
        private final View root;

        public TrainsTab(Activity a, Store store, TrainRepo repo) {
            this.a = a;
            this.store = store;
            this.repo = repo;
            ScrollView sc = new ScrollView(a);
            LinearLayout col = new LinearLayout(a);
            col.setOrientation(LinearLayout.VERTICAL);
            col.setPadding(Ui.dp(a, 16), Ui.dp(a, 8), Ui.dp(a, 16), Ui.dp(a, 24));
            sc.addView(col);
            root = sc;

            LinearLayout searchBox = new LinearLayout(a);
            searchBox.setOrientation(LinearLayout.HORIZONTAL);
            searchBox.setGravity(Gravity.CENTER_VERTICAL);
            searchBox.setBackground(Ui.rounded(a, Color.WHITE, Ui.BORDER, 16));
            searchBox.setPadding(Ui.dp(a, 12), Ui.dp(a, 2), Ui.dp(a, 12), Ui.dp(a, 2));
            search = new EditText(a);
            search.setTextSize(14);
            search.setHint("ابحث في " + repo.count() + " رحلة");
            search.setBackgroundColor(Color.TRANSPARENT);
            searchBox.addView(search, new LinearLayout.LayoutParams(0, -2, 1f));
            TextView mag = Ui.text(a, "🔍", 15, Ui.ACCENT, false);
            searchBox.addView(mag);
            col.addView(searchBox);

            HorizontalScrollView hs = new HorizontalScrollView(a);
            chips = new LinearLayout(a);
            chips.setOrientation(LinearLayout.HORIZONTAL);
            hs.addView(chips);
            col.addView(hs, new LinearLayout.LayoutParams(-1, -2));

            list = new LinearLayout(a);
            list.setOrientation(LinearLayout.VERTICAL);
            col.addView(list);

            search.addTextChangedListener(new TextWatcher() {
                @Override public void beforeTextChanged(CharSequence s, int a1, int b1, int c1) { }
                @Override public void onTextChanged(CharSequence s, int a1, int b1, int c1) { }
                @Override public void afterTextChanged(Editable s) {
                    query = s.toString().trim();
                    render();
                }
            });
            render();
        }

        public View view() { return root; }

        private void render() {
            List<TrainRepo.TrainInfo> base = repo.all();
            Map<String, Integer> counts = repo.typeCounts(base);
            chips.removeAllViews();
            for (Map.Entry<String, Integer> e : counts.entrySet()) {
                final String k = e.getKey();
                chips.addView(Ui.chip(a, k, e.getValue(), k.equals(typeKey), v -> {
                    typeKey = k.equals(typeKey) ? null : k;
                    render();
                }));
            }
            final List<TrainRepo.TrainInfo> shown = repo.filter(base, query, typeKey);
            search.setHint("ابحث في " + shown.size() + " رحلة");
            list.removeAllViews();
            if (shown.isEmpty()) {
                TextView empty = Ui.text(a, "مفيش رحلة مطابقة. جرّب كلمة تانية أو شيل الفلتر.", 12, Ui.MUTED, false);
                empty.setPadding(Ui.dp(a, 6), Ui.dp(a, 14), Ui.dp(a, 6), 0);
                list.addView(empty);
                return;
            }
            final Map<String, String> names = store.stationLabels(idsOf(shown));
            final int[] shownCount = {0};
            final Runnable[] more = new Runnable[1];
            more[0] = () -> {
                int end = Math.min(shown.size(), shownCount[0] + PAGE);
                for (int i = shownCount[0]; i < end; i++) {
                    final TrainRepo.TrainInfo t = shown.get(i);
                    list.addView(trainCard(t, names, v -> showTrain(a, store, t, names)));
                }
                shownCount[0] = end;
                if (end < shown.size()) {
                    Button b = new Button(a);
                    b.setText("عرض المزيد (" + (shown.size() - end) + ")");
                    b.setAllCaps(false);
                    b.setTextColor(Ui.ACCENT);
                    b.setBackgroundColor(Color.TRANSPARENT);
                    b.setOnClickListener(v -> {
                        list.removeView(b);
                        more[0].run();
                    });
                    list.addView(b);
                }
            };
            more[0].run();
        }

        private View trainCard(final TrainRepo.TrainInfo t, Map<String, String> names, View.OnClickListener click) {
            LinearLayout row = new LinearLayout(a);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setBackground(Ui.rounded(a, Color.WHITE, Ui.BORDER, 16));
            row.setPadding(Ui.dp(a, 12), Ui.dp(a, 12), Ui.dp(a, 12), Ui.dp(a, 12));
            LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(-1, -2);
            rlp.setMargins(0, Ui.dp(a, 7), 0, 0);
            row.setLayoutParams(rlp);

            TextView num = Ui.text(a, t.name, 15, Ui.NAVY, true);
            num.setGravity(Gravity.CENTER);
            num.setBackground(Ui.rounded(a, Ui.CANVAS, Ui.BORDER, 12));
            num.setPadding(Ui.dp(a, 10), Ui.dp(a, 8), Ui.dp(a, 10), Ui.dp(a, 8));
            row.addView(num);

            LinearLayout mid = new LinearLayout(a);
            mid.setOrientation(LinearLayout.VERTICAL);
            mid.setPadding(Ui.dp(a, 10), 0, 0, 0);
            TextView route = Ui.text(a, name(names, t.fromId) + " ، " + name(names, t.toId), 13, Ui.INK, true);
            TextView times = Ui.text(a, TrainRepo.hm(t.dep) + "  ←  " + TrainRepo.hm(t.arr) + "   ·   " + t.stops + " محطة",
                    11, Ui.MUTED, false);
            times.setPadding(0, Ui.dp(a, 4), 0, 0);
            mid.addView(route);
            mid.addView(times);
            row.addView(mid, new LinearLayout.LayoutParams(0, -2, 1f));

            TextView type = Ui.text(a, TrainRepo.key(t.type), 11, Ui.ACCENT, true);
            type.setBackground(Ui.rounded(a, Ui.CANVAS, 0, 10));
            type.setPadding(Ui.dp(a, 8), Ui.dp(a, 4), Ui.dp(a, 8), Ui.dp(a, 4));
            row.addView(type);

            row.setOnClickListener(click);
            return row;
        }
    }

    // ---------------- menu ----------------

    public static View menu(final Activity a, final Store store, final Nav nav) {
        ScrollView sc = new ScrollView(a);
        LinearLayout col = new LinearLayout(a);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(Ui.dp(a, 16), Ui.dp(a, 8), Ui.dp(a, 16), Ui.dp(a, 24));
        sc.addView(col);

        col.addView(menuRow(a, "⚙", "الإعدادات وتحديث البيانات", "تحديث قاعدة البيانات وإظهار آخر تحديث", v -> nav.openSettings()));
        col.addView(menuRow(a, "ℹ", "عن التطبيق", "النسخة ومصدر البيانات", v -> new AlertDialog.Builder(a)
                .setTitle("عن التطبيق")
                .setMessage("قطر مصر — الإصدار 1.0\n\nالمواعيد من جدول قطارات سكك حديد مصر المحفوظ داخل التطبيق. "
                        + "الأسعار بتظهر فقط لما نظام الحجز يرجّعها، وغير كده بنقول إنها غير متاحة.\n\n"
                        + "الجدول اللي عندنا فيه " + TrainRepo.get(store).count() + " قطار و"
                        + store.countStations() + " محطة.")
                .setPositiveButton("تم", null)
                .show()));
        col.addView(menuRow(a, "🗑", "مسح آخر ما شاهدته", "يشيل سجل القطارات اللي فتحتها", v -> new AlertDialog.Builder(a)
                .setTitle("مسح آخر ما شاهدته")
                .setMessage("هيتشال السجل من التطبيق.")
                .setNegativeButton("إلغاء", null)
                .setPositiveButton("امسح", (d, w) -> {
                    store.clearViewed();
                    nav.refreshTabs();
                })
                .show()));

        TextView note = Ui.text(a, "الإصدار 1.0", 11, 0xFF888888, false);
        note.setPadding(Ui.dp(a, 6), Ui.dp(a, 20), Ui.dp(a, 6), 0);
        col.addView(note);
        return sc;
    }

    private static View menuRow(Activity a, String glyph, String title, String sub, View.OnClickListener click) {
        LinearLayout row = new LinearLayout(a);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setBackground(Ui.rounded(a, Color.WHITE, Ui.BORDER, 16));
        row.setPadding(Ui.dp(a, 14), Ui.dp(a, 14), Ui.dp(a, 14), Ui.dp(a, 14));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.setMargins(0, Ui.dp(a, 8), 0, 0);
        row.setLayoutParams(lp);

        TextView g = Ui.text(a, glyph, 18, Ui.ACCENT, true);
        g.setGravity(Gravity.CENTER);
        g.setPadding(0, 0, Ui.dp(a, 12), 0);
        row.addView(g);

        LinearLayout texts = new LinearLayout(a);
        texts.setOrientation(LinearLayout.VERTICAL);
        texts.addView(Ui.text(a, title, 14, Ui.NAVY, true));
        TextView s = Ui.text(a, sub, 11, Ui.MUTED, false);
        s.setPadding(0, Ui.dp(a, 3), 0, 0);
        texts.addView(s);
        row.addView(texts, new LinearLayout.LayoutParams(0, -2, 1f));

        row.setOnClickListener(click);
        return row;
    }

    // ---------------- shared ----------------

    public static void showTrain(final Activity a, final Store store, final TrainRepo.TrainInfo t,
                                 final Map<String, String> names) {
        try {
            store.touchViewed(t.name);
        } catch (Throwable ignored) {
        }
        final StringBuilder sb = new StringBuilder();
        for (int i = 0; i < t.stopIds.size(); i++) {
            String nm = names.get(t.stopIds.get(i));
            sb.append(pad(TrainRepo.hm(t.stopArr.get(i)))).append("  وصول   ")
              .append(pad(TrainRepo.hm(t.stopDep.get(i)))).append("  قيام   ")
              .append(nm == null ? t.stopIds.get(i) : nm).append("\n");
        }
        new AlertDialog.Builder(a)
                .setTitle("قطار " + t.name + " · " + t.stops + " محطة")
                .setMessage(sb.toString())
                .setPositiveButton("تم", null)
                .show();
    }

    private static String pad(String s) {
        StringBuilder b = new StringBuilder(s);
        while (b.length() < 14) b.append(' ');
        return b.toString();
    }

    private static String name(Map<String, String> names, String id) {
        String n = names.get(id);
        return n == null ? id : n;
    }

    private static List<String> idsOf(List<TrainRepo.TrainInfo> list) {
        List<String> ids = new ArrayList<>();
        for (TrainRepo.TrainInfo t : list) {
            ids.add(t.fromId);
            ids.add(t.toId);
        }
        return ids;
    }
}
