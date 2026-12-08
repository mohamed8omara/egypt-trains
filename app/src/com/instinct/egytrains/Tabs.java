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

/**
 * The four tab screens. Every number shown is computed from the timetable we ship.
 *
 * Each screen keeps its own state (chosen stations, class filter, search text) and can rebuild
 * itself in place, so coming back from a train detail or from Settings does not throw away what
 * the person had picked.
 */
public class Tabs {

    public interface Nav {
        void openSearch();
        void openSettings();
        void refreshTabs();
    }

    /** One tab: its view, and a way to rebuild it against the current timetable. */
    public interface Screen {
        View view();
        void refresh();
    }

    private static final int PAGE = 60;

    // ---------------- home ----------------

    public static class HomeTab implements Screen {
        private final Activity a;
        private final Store store;
        private final Nav nav;
        private final ScrollView root;
        private final LinearLayout col;

        public HomeTab(Activity a, Store store, Nav nav) {
            this.a = a;
            this.store = store;
            this.nav = nav;
            root = new ScrollView(a);
            col = new LinearLayout(a);
            col.setOrientation(LinearLayout.VERTICAL);
            col.setPadding(Ui.dp(a, 16), Ui.dp(a, 8), Ui.dp(a, 16), Ui.dp(a, 24));
            root.addView(col);
            refresh();
        }

        public View view() { return root; }

        public void refresh() {
            col.removeAllViews();
            final TrainRepo repo = TrainRepo.get(store);

            LinearLayout card = new LinearLayout(a);
            card.setOrientation(LinearLayout.HORIZONTAL);
            card.setGravity(Gravity.CENTER_VERTICAL);
            card.setBackground(Ui.rounded(a, Ui.CARD, Ui.BORDER, 20));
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

            final List<String[]> viewed = store.viewed(8);

            LinearLayout head = new LinearLayout(a);
            head.setOrientation(LinearLayout.HORIZONTAL);
            head.setGravity(Gravity.CENTER_VERTICAL);
            head.setPadding(0, Ui.dp(a, 18), 0, Ui.dp(a, 4));
            TextView h = Ui.text(a, "آخر ما شاهدته", 15, Ui.NAVY, true);
            head.addView(h, new LinearLayout.LayoutParams(0, -2, 1f));
            if (!viewed.isEmpty()) {
                TextView clear = Ui.text(a, "مسح الكل", 12, Ui.ACCENT, true);
                clear.setPadding(Ui.dp(a, 8), Ui.dp(a, 4), Ui.dp(a, 8), Ui.dp(a, 4));
                clear.setOnClickListener(v -> new Ui.FB(a, Ui.dialogTheme())
                        .setTitle("مسح آخر ما شاهدته")
                        .setMessage("هيتشال سجل القطارات اللي شفتها من التطبيق.")
                        .setNegativeButton("إلغاء", null)
                        .setPositiveButton("امسح", (d, w) -> {
                            store.clearViewed();
                            nav.refreshTabs();
                        })
                        .show());
                head.addView(clear);
            }
            col.addView(head);

            if (viewed.isEmpty()) {
                TextView empty = Ui.text(a, "لسه ما شفتش أي قطار. افتح تبويب القطارات واختار قطار لعرض محطاته.", 12, Ui.MUTED, false);
                empty.setPadding(Ui.dp(a, 6), Ui.dp(a, 14), Ui.dp(a, 6), 0);
                col.addView(empty);
                return;
            }

            int shownRows = 0;
            LinearLayout rows = new LinearLayout(a);
            rows.setOrientation(LinearLayout.VERTICAL);
            for (String[] v : viewed) {
                final TrainRepo.TrainInfo t = repo.byName(v[0]);
                if (t == null) continue;
                rows.addView(Ui.trainRow(a, t, repo.label(t.fromId), repo.label(t.toId), t.dep, t.arr,
                        x -> TrainActivity.open(a, t.name)));
                shownRows++;
            }
            if (shownRows == 0) {
                // The history can name trains the current timetable no longer has after an update.
                TextView gone = Ui.text(a, "القطارات اللي في السجل مش موجودة في الجدول الحالي. افتح تبويب القطارات واختار قطار تاني.", 12, Ui.MUTED, false);
                gone.setPadding(Ui.dp(a, 6), Ui.dp(a, 14), Ui.dp(a, 6), 0);
                col.addView(gone);
                return;
            }
            col.addView(Ui.tableHeader(a));
            col.addView(rows);
        }
    }

    // ---------------- stations ----------------

    public static class StationsTab implements Screen {
        private final Activity a;
        private final Store store;
        private String fromId, toId, typeKey;
        private final LinearLayout col;
        private final LinearLayout chips;
        private final LinearLayout list;
        private final TextView line;
        private final Button fromBtn, toBtn;
        private final View root;

        public StationsTab(Activity a, Store store) {
            this.a = a;
            this.store = store;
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
            swap.setBackground(Ui.rounded(a, Ui.CARD, Ui.BORDER, 20));
            swap.setPadding(Ui.dp(a, 10), Ui.dp(a, 4), Ui.dp(a, 10), Ui.dp(a, 4));
            LinearLayout swapRow = new LinearLayout(a);
            swapRow.setGravity(Gravity.CENTER);
            swapRow.setPadding(0, Ui.dp(a, 6), 0, Ui.dp(a, 6));
            swapRow.addView(swap);
            swap.setOnClickListener(v -> {
                String t = fromId;
                fromId = toId;
                toId = t;
                typeKey = null;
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

        public View view() { return root; }

        public void refresh() { render(); }

        private TrainRepo repo() { return TrainRepo.get(store); }

        private Button stationButton(String text) {
            Button b = new Button(a);
            b.setText(text);
            b.setAllCaps(false);
            b.setTextSize(15);
            b.setTextColor(Ui.NAVY);
            b.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
            b.setGravity(Gravity.CENTER_VERTICAL | Gravity.RIGHT);
            b.setBackground(Ui.rounded(a, Ui.CARD, Ui.BORDER, 16));
            b.setPadding(Ui.dp(a, 16), Ui.dp(a, 10), Ui.dp(a, 16), Ui.dp(a, 10));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
            lp.setMargins(0, Ui.dp(a, 4), 0, Ui.dp(a, 4));
            b.setLayoutParams(lp);
            return b;
        }

        private String labelOf(String id) {
            if (id == null) return "";
            return repo().label(id);
        }

        private void pick(final boolean isFrom) {
            final List<Store.Station> all = store.allStations();
            final LinearLayout box = new LinearLayout(a);
            box.setOrientation(LinearLayout.VERTICAL);
            box.setPadding(Ui.dp(a, 12), Ui.dp(a, 8), Ui.dp(a, 12), 0);
            final EditText search = new EditText(a);
            search.setHint("ابحث عن محطة");
            search.setTextColor(Ui.NAVY);
            search.setHintTextColor(Ui.MUTED);
            box.addView(search);
            TextView legend = Ui.text(a, "● محطة رئيسية   ·   ○ محطة فرعية", 11, Ui.MUTED, false);
            legend.setPadding(Ui.dp(a, 4), Ui.dp(a, 2), Ui.dp(a, 4), Ui.dp(a, 6));
            box.addView(legend);
            final ListView lv = new ListView(a);
            final List<String> labels = new ArrayList<>();
            for (Store.Station s : all) labels.add(mark(s));
            final ArrayAdapter<String> ad = new ArrayAdapter<String>(a, android.R.layout.simple_list_item_1, labels) {
                @Override public View getView(int position, View convert, android.view.ViewGroup parent) {
                    TextView tv = (TextView) super.getView(position, convert, parent);
                    tv.setTextColor(Ui.NAVY);
                    return tv;
                }
            };
            lv.setAdapter(ad);
            box.addView(lv, new LinearLayout.LayoutParams(-1, Ui.dp(a, 320)));
            final AlertDialog dlg = new Ui.FB(a, Ui.dialogTheme()).setTitle("اختر المحطة").setView(box)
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
                    for (Store.Station st : filtered) labels.add(mark(st));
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
            if (toId != null && toId.equals(fromId)) {
                line.setText("المحطتان متطابقتان — اختار محطة وصول مختلفة.");
                return;
            }
            final TrainRepo repo = repo();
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
                // A station with no departures can still be the end of a run. Say which it is
                // instead of a bare zero that would read like "nothing happens here".
                int calls = repo.callingCount(fromId);
                String msg = (toId == null && calls > 0)
                        ? "مفيش قطارات بتقوم من المحطة دي، لكن فيه " + calls + " قطار بيوصلها وينتهي فيها في الجدول اللي عندنا."
                        : "مفيش قطارات من المحطة دي للاتجاه ده في الجدول اللي عندنا.";
                TextView empty = Ui.text(a, msg, 12, Ui.MUTED, false);
                empty.setPadding(Ui.dp(a, 6), Ui.dp(a, 14), Ui.dp(a, 6), 0);
                list.addView(empty);
                return;
            }
            fill(shown);
        }

        private void fill(final List<TrainRepo.TrainInfo> shown) {
            final TrainRepo repo = repo();
            final int[] shownCount = {0};
            final Runnable[] more = new Runnable[1];
            more[0] = () -> {
                int end = Math.min(shown.size(), shownCount[0] + PAGE);
                for (int i = shownCount[0]; i < end; i++) {
                    final TrainRepo.TrainInfo t = shown.get(i);
                    int dep = repo.depAt(t, fromId) >= 0 ? repo.depAt(t, fromId) : t.dep;
                    int arr = toId != null && repo.arrAt(t, toId) >= 0 ? repo.arrAt(t, toId) : t.arr;
                    String toName = toId != null ? repo.label(toId) : repo.label(t.toId);
                    list.addView(Ui.trainRow(a, t, repo.label(fromId), toName, dep, arr,
                            v -> TrainActivity.open(a, t.name)));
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

    /** Main or branch marker for the station pickers. It is a label only: nothing is filtered by it. */
    static String mark(Store.Station s) {
        return (s.starter ? "● " : "○ ") + s.label();
    }

    // ---------------- trains ----------------

    public static class TrainsTab implements Screen {
        private final Activity a;
        private final Store store;
        private String typeKey;
        private String query = "";
        private final LinearLayout chips;
        private final LinearLayout list;
        private final EditText search;
        private final View root;

        public TrainsTab(Activity a, Store store) {
            this.a = a;
            this.store = store;
            ScrollView sc = new ScrollView(a);
            LinearLayout col = new LinearLayout(a);
            col.setOrientation(LinearLayout.VERTICAL);
            col.setPadding(Ui.dp(a, 16), Ui.dp(a, 8), Ui.dp(a, 16), Ui.dp(a, 24));
            sc.addView(col);
            root = sc;

            LinearLayout searchBox = new LinearLayout(a);
            searchBox.setOrientation(LinearLayout.HORIZONTAL);
            searchBox.setGravity(Gravity.CENTER_VERTICAL);
            searchBox.setBackground(Ui.rounded(a, Ui.CARD, Ui.BORDER, 16));
            searchBox.setPadding(Ui.dp(a, 12), Ui.dp(a, 2), Ui.dp(a, 12), Ui.dp(a, 2));
            search = new EditText(a);
            search.setTextSize(14);
            search.setTextColor(Ui.NAVY);
            search.setHintTextColor(Ui.MUTED);
            search.setHint("ابحث في " + TrainRepo.get(store).count() + " رحلة");
            search.setBackgroundColor(Color.TRANSPARENT);
            searchBox.addView(search, new LinearLayout.LayoutParams(0, -2, 1f));
            final TextView mag = Ui.text(a, "🔍", 15, Ui.ACCENT, false);
            mag.setPadding(Ui.dp(a, 6), 0, 0, 0);
            mag.setOnClickListener(v -> search.requestFocus());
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

        public void refresh() { render(); }

        private void render() {
            final TrainRepo repo = TrainRepo.get(store);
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
                TextView empty = Ui.text(a, query.isEmpty()
                        ? "مفيش رحلة مطابقة للفلتر. شيل الفلتر وجرّب تاني."
                        : "مفيش رحلة بالرقم أو المحطة دي. جرّب رقم قطار أو اسم محطة تانية.", 12, Ui.MUTED, false);
                empty.setPadding(Ui.dp(a, 6), Ui.dp(a, 14), Ui.dp(a, 6), 0);
                list.addView(empty);
                return;
            }
            final int[] shownCount = {0};
            final Runnable[] more = new Runnable[1];
            more[0] = () -> {
                int end = Math.min(shown.size(), shownCount[0] + PAGE);
                for (int i = shownCount[0]; i < end; i++) {
                    final TrainRepo.TrainInfo t = shown.get(i);
                    list.addView(trainCard(repo, t, v -> TrainActivity.open(a, t.name)));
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

        private View trainCard(TrainRepo repo, final TrainRepo.TrainInfo t, View.OnClickListener click) {
            LinearLayout row = new LinearLayout(a);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setBackground(Ui.rounded(a, Ui.CARD, Ui.BORDER, 16));
            row.setPadding(Ui.dp(a, 12), Ui.dp(a, 12), Ui.dp(a, 12), Ui.dp(a, 12));
            LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(-1, -2);
            rlp.setMargins(0, Ui.dp(a, 7), 0, 0);
            row.setLayoutParams(rlp);

            TextView num = Ui.text(a, t.name, 15, Ui.NAVY, true);
            num.setGravity(Gravity.CENTER);
            num.setBackground(Ui.rounded(a, Ui.CANVAS, Ui.BORDER, 12));
            num.setPadding(Ui.dp(a, 12), Ui.dp(a, 8), Ui.dp(a, 12), Ui.dp(a, 8));
            num.setSingleLine(true);
            num.setMinWidth(Ui.dp(a, 60));
            LinearLayout.LayoutParams numLp = new LinearLayout.LayoutParams(-2, -2, 0f);
            numLp.setMarginEnd(Ui.dp(a, 14));
            row.addView(num, numLp);

            LinearLayout mid = new LinearLayout(a);
            mid.setOrientation(LinearLayout.VERTICAL);
            mid.setPaddingRelative(0, 0, Ui.dp(a, 10), 0);
            TextView route = Ui.text(a, repo.label(t.fromId) + " ، " + repo.label(t.toId), 13, Ui.INK, true);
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

    public static class MenuTab implements Screen {
        private final Activity a;
        private final Store store;
        private final Nav nav;
        private final ScrollView root;
        private final LinearLayout col;

        public MenuTab(Activity a, Store store, Nav nav) {
            this.a = a;
            this.store = store;
            this.nav = nav;
            root = new ScrollView(a);
            col = new LinearLayout(a);
            col.setOrientation(LinearLayout.VERTICAL);
            col.setPadding(Ui.dp(a, 16), Ui.dp(a, 8), Ui.dp(a, 16), Ui.dp(a, 24));
            root.addView(col);
            refresh();
        }

        public View view() { return root; }

        public void refresh() {
            col.removeAllViews();
            col.addView(menuRow(a, "⚙", "الإعدادات وتحديث البيانات", "تحديث قاعدة البيانات وإظهار آخر تحديث", v -> nav.openSettings()));
            col.addView(menuRow(a, "ℹ", "عن التطبيق", "النسخة ومصدر البيانات", v -> new Ui.FB(a, Ui.dialogTheme())
                    .setTitle("عن التطبيق")
                    .setMessage("قطارات مصر — الإصدار " + MainActivity.VERSION_NAME + "\n\n"
                            + "المواعيد من جدول قطارات سكك حديد مصر المحفوظ داخل التطبيق. "
                            + "الأسعار بتظهر فقط لما نظام الحجز يرجّعها، وغير كده بنقول إنها غير متاحة.\n\n"
                            + "الجدول اللي عندنا فيه " + TrainRepo.get(store).count() + " قطار و"
                            + store.countStations() + " محطة.")
                    .setPositiveButton("تم", null)
                    .show()));
            col.addView(menuRow(a, "🗑", "مسح آخر ما شاهدته", "يشيل سجل القطارات اللي فتحتها", v -> new Ui.FB(a, Ui.dialogTheme())
                    .setTitle("مسح آخر ما شاهدته")
                    .setMessage("هيتشال السجل من التطبيق.")
                    .setNegativeButton("إلغاء", null)
                    .setPositiveButton("امسح", (d, w) -> {
                        store.clearViewed();
                        nav.refreshTabs();
                    })
                    .show()));

            TextView note = Ui.text(a, "الإصدار " + MainActivity.VERSION_NAME, 11, Ui.MUTED, false);
            note.setPadding(Ui.dp(a, 6), Ui.dp(a, 20), Ui.dp(a, 6), 0);
            col.addView(note);
        }
    }

    private static View menuRow(Activity a, String glyph, String title, String sub, View.OnClickListener click) {
        LinearLayout row = new LinearLayout(a);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setBackground(Ui.rounded(a, Ui.CARD, Ui.BORDER, 16));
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
}
