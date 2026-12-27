package io.github.adekbat307.rigcore.ui;

import android.content.Context;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import io.github.adekbat307.rigcore.core.AppPrefs;
import io.github.adekbat307.rigcore.core.ReferenceCatalog;
import io.github.adekbat307.rigcore.core.ThemeTokens;

import java.util.List;

/**
 * Built-in Linux man-page style reference manual ("man rigcore") with live search,
 * category filter, and Simple / Technical / Dual reading modes.
 */
public final class ManualTabView {

    private final Context ctx;
    private final AppPrefs prefs;
    private final ThemeTokens.Palette p;

    private final LinearLayout root;
    private EditText searchInput;
    private LinearLayout categoryRow;
    private TextView countBanner;
    private LinearLayout entriesContainer;
    private ScrollView listScroll;

    private ReferenceCatalog.DocCategory activeCategory = ReferenceCatalog.DocCategory.ALL;
    private int detailMode; // 0 = Simple, 1 = Technical, 2 = Both
    private String currentQuery = "";

    public ManualTabView(Context ctx, AppPrefs prefs, ThemeTokens.Palette palette) {
        this.ctx = ctx;
        this.prefs = prefs;
        this.p = palette;
        this.detailMode = prefs.getManualDetailMode();
        this.root = new LinearLayout(ctx);
        this.root.setOrientation(LinearLayout.VERTICAL);
        buildContent();
    }

    public View getView() {
        return root;
    }

    public void openCategory(ReferenceCatalog.DocCategory category) {
        this.activeCategory = category != null ? category : ReferenceCatalog.DocCategory.ALL;
        this.currentQuery = "";
        if (searchInput != null && searchInput.getText().length() > 0) {
            searchInput.setText("");
        }
        rebuildCategoryChips();
        renderEntries();
        if (listScroll != null) {
            listScroll.scrollTo(0, 0);
        }
    }

    private void buildContent() {
        int pad = ThemeTokens.dp(ctx, 14);

        LinearLayout header = new LinearLayout(ctx);
        header.setOrientation(LinearLayout.VERTICAL);
        header.setPadding(pad, ThemeTokens.dp(ctx, 8), pad, ThemeTokens.dp(ctx, 6));

        TextView intro = new TextView(ctx);
        intro.setText("man rigcore(1) · Справочник: что делает каждая функция и как она работает в ядре");
        intro.setTextColor(p.textSecondary);
        intro.setTextSize(11f);
        intro.setTypeface(ThemeTokens.monoFont(ctx, false));
        intro.setPadding(0, 0, 0, ThemeTokens.dp(ctx, 8));
        header.addView(intro);

        // Reading level selector: Simple | Technical | Both
        UiComponents.SegmentedBar levelBar = new UiComponents.SegmentedBar(
                ctx, p,
                new String[]{"Просто", "Подробно", "Всё сразу"},
                detailMode,
                idx -> {
                    detailMode = idx;
                    prefs.setManualDetailMode(idx);
                    renderEntries();
                }
        );
        header.addView(levelBar.root);

        // Live search input
        searchInput = new EditText(ctx);
        searchInput.setHint("Поиск: mglru, uclamp, sconfig, zram, bypass, fpsgo...");
        searchInput.setHintTextColor(p.textMuted);
        searchInput.setTextColor(p.textPrimary);
        searchInput.setTextSize(12.5f);
        searchInput.setSingleLine(true);
        searchInput.setTypeface(ThemeTokens.monoFont(ctx, false));
        int sh = ThemeTokens.dp(ctx, 12);
        int sv = ThemeTokens.dp(ctx, 9);
        searchInput.setPadding(sh, sv, sh, sv);
        searchInput.setBackground(UiComponents.makeStyledDrawable(
                ctx, p.surface, p.border, 1, p.style.controlRadiusDp));
        LinearLayout.LayoutParams sLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        sLp.topMargin = ThemeTokens.dp(ctx, 8);
        header.addView(searchInput, sLp);

        searchInput.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
                currentQuery = s != null ? s.toString() : "";
                renderEntries();
            }
            @Override public void afterTextChanged(Editable s) {}
        });

        // Horizontal category strip
        HorizontalScrollView catScroll = new HorizontalScrollView(ctx);
        catScroll.setHorizontalScrollBarEnabled(false);
        categoryRow = new LinearLayout(ctx);
        categoryRow.setOrientation(LinearLayout.HORIZONTAL);
        categoryRow.setPadding(0, ThemeTokens.dp(ctx, 8), 0, ThemeTokens.dp(ctx, 4));
        catScroll.addView(categoryRow);
        header.addView(catScroll);

        countBanner = new TextView(ctx);
        countBanner.setTextColor(p.textMuted);
        countBanner.setTextSize(10.5f);
        countBanner.setTypeface(ThemeTokens.monoFont(ctx, false));
        countBanner.setPadding(0, ThemeTokens.dp(ctx, 2), 0, ThemeTokens.dp(ctx, 2));
        header.addView(countBanner);

        root.addView(header);

        View div = new View(ctx);
        div.setBackgroundColor(p.border);
        root.addView(div, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, Math.max(1, ThemeTokens.dp(ctx, 1))));

        listScroll = new ScrollView(ctx);
        listScroll.setFillViewport(true);
        entriesContainer = new LinearLayout(ctx);
        entriesContainer.setOrientation(LinearLayout.VERTICAL);
        entriesContainer.setPadding(pad, ThemeTokens.dp(ctx, 10), pad, ThemeTokens.dp(ctx, 24));
        listScroll.addView(entriesContainer);
        root.addView(listScroll, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));

        rebuildCategoryChips();
        renderEntries();
    }

    private void rebuildCategoryChips() {
        if (categoryRow == null) return;
        categoryRow.removeAllViews();
        ReferenceCatalog.DocCategory[] cats = ReferenceCatalog.DocCategory.values();
        int gap = ThemeTokens.dp(ctx, 6);
        int hp = ThemeTokens.dp(ctx, 10);
        int vp = ThemeTokens.dp(ctx, 7);

        for (int i = 0; i < cats.length; i++) {
            final ReferenceCatalog.DocCategory cat = cats[i];
            boolean active = (cat == activeCategory);
            TextView chip = new TextView(ctx);
            chip.setText(cat.label);
            chip.setTextSize(11f);
            chip.setTypeface(ThemeTokens.monoFont(ctx, active));
            chip.setTextColor(active ? p.accent : p.textSecondary);
            chip.setGravity(Gravity.CENTER);
            chip.setPadding(hp, vp, hp, vp);
            chip.setMinHeight(ThemeTokens.dp(ctx, 36));
            chip.setBackground(UiComponents.makeStyledDrawable(
                    ctx,
                    active ? p.accentMuted : p.surface,
                    active ? p.accent : p.border,
                    1,
                    p.style.controlRadiusDp
            ));
            chip.setOnClickListener(v -> {
                activeCategory = cat;
                rebuildCategoryChips();
                renderEntries();
                if (listScroll != null) listScroll.scrollTo(0, 0);
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            if (i < cats.length - 1) lp.rightMargin = gap;
            categoryRow.addView(chip, lp);
        }
    }

    private void renderEntries() {
        if (entriesContainer == null) return;
        entriesContainer.removeAllViews();

        List<ReferenceCatalog.DocEntry> items = ReferenceCatalog.filter(activeCategory, currentQuery);
        int total = ReferenceCatalog.allEntries().size();
        String modeLabel = detailMode == 0 ? "Просто" : (detailMode == 1 ? "Подробно" : "Просто + Ядро");
        countBanner.setText("Разделов: " + items.size() + " / " + total + " · Режим: " + modeLabel);

        if (items.isEmpty()) {
            entriesContainer.addView(UiComponents.makeNoticeBanner(
                    ctx, p, "По запросу «" + currentQuery + "» ничего не найдено. Попробуйте: zram, mglru, sconfig, uclamp, fpsgo.", false));
            return;
        }

        int gap = ThemeTokens.dp(ctx, 10);
        for (int i = 0; i < items.size(); i++) {
            View card = buildDocCard(items.get(i));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            if (i < items.size() - 1) lp.bottomMargin = gap;
            entriesContainer.addView(card, lp);
        }
    }

    private View buildDocCard(ReferenceCatalog.DocEntry entry) {
        LinearLayout card = UiComponents.makeSurfaceSection(ctx, p);

        // Title + Risk badge row
        LinearLayout topRow = new LinearLayout(ctx);
        topRow.setOrientation(LinearLayout.HORIZONTAL);
        topRow.setGravity(Gravity.CENTER_VERTICAL);

        TextView title = new TextView(ctx);
        title.setText(entry.title);
        title.setTextColor(p.textPrimary);
        title.setTextSize(13.5f);
        title.setTypeface(ThemeTokens.uiFont(ctx, p, true));
        LinearLayout.LayoutParams tLp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        tLp.rightMargin = ThemeTokens.dp(ctx, 8);
        topRow.addView(title, tLp);

        int riskColor = entry.risk == ReferenceCatalog.RiskLevel.EXPERIMENTAL
                ? p.accent
                : (entry.risk == ReferenceCatalog.RiskLevel.MODERATE ? p.warn : p.ok);
        TextView badge = new TextView(ctx);
        badge.setText(entry.risk.tag);
        badge.setTextColor(riskColor);
        badge.setTextSize(10f);
        badge.setTypeface(ThemeTokens.monoFont(ctx, true));
        int bh = ThemeTokens.dp(ctx, 6);
        int bv = ThemeTokens.dp(ctx, 3);
        badge.setPadding(bh, bv, bh, bv);
        badge.setBackground(UiComponents.makeStyledDrawable(ctx, p.bg, riskColor, 1, p.style.controlRadiusDp));
        topRow.addView(badge);
        card.addView(topRow);

        // Location + Sysfs/API path
        TextView loc = new TextView(ctx);
        loc.setText("Где: " + entry.whereInApp);
        loc.setTextColor(p.accent);
        loc.setTextSize(10.5f);
        loc.setTypeface(ThemeTokens.monoFont(ctx, false));
        loc.setPadding(0, ThemeTokens.dp(ctx, 5), 0, ThemeTokens.dp(ctx, 2));
        card.addView(loc);

        TextView path = new TextView(ctx);
        path.setText(entry.pathOrApi);
        path.setTextColor(p.textMuted);
        path.setTextSize(10f);
        path.setTypeface(ThemeTokens.monoFont(ctx, false));
        path.setPadding(0, 0, 0, ThemeTokens.dp(ctx, 6));
        card.addView(path);

        // Collapsible body (expanded by default so reading is instant)
        LinearLayout body = new LinearLayout(ctx);
        body.setOrientation(LinearLayout.VERTICAL);

        if (detailMode == 0 || detailMode == 2) {
            body.addView(buildTextBlock("ПРОСТЫМ ЯЗЫКОМ", entry.simpleText, p.ok, false));
        }
        if (detailMode == 1 || detailMode == 2) {
            View techBlock = buildTextBlock("ПОДРОБНО / КАК РАБОТАЕТ В ЯДРЕ", entry.technicalText, p.accent, true);
            if (detailMode == 2) {
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
                lp.topMargin = ThemeTokens.dp(ctx, 7);
                body.addView(techBlock, lp);
            } else {
                body.addView(techBlock);
            }
        }

        // Tip line
        TextView tip = new TextView(ctx);
        tip.setText("Рекомендация: " + entry.tips);
        tip.setTextColor(p.textSecondary);
        tip.setTextSize(11.5f);
        tip.setTypeface(ThemeTokens.uiFont(ctx, p, false));
        tip.setLineSpacing(0f, 1.15f);
        tip.setPadding(0, ThemeTokens.dp(ctx, 7), 0, 0);
        body.addView(tip);

        card.addView(body);

        // Tap title row to fold/unfold long cards
        topRow.setOnClickListener(v -> body.setVisibility(body.getVisibility() == View.VISIBLE ? View.GONE : View.VISIBLE));
        return card;
    }

    private View buildTextBlock(String headerText, String contentText, int labelColor, boolean technicalBox) {
        LinearLayout box = new LinearLayout(ctx);
        box.setOrientation(LinearLayout.VERTICAL);
        int hp = ThemeTokens.dp(ctx, 10);
        int vp = ThemeTokens.dp(ctx, 8);
        box.setPadding(hp, vp, hp, vp);
        box.setBackground(UiComponents.makeStyledDrawable(
                ctx,
                technicalBox ? p.bg : p.surfaceElevated,
                p.border,
                1,
                p.style.controlRadiusDp
        ));

        TextView hdr = new TextView(ctx);
        hdr.setText("[ " + headerText + " ]");
        hdr.setTextColor(labelColor);
        hdr.setTextSize(10f);
        hdr.setTypeface(ThemeTokens.monoFont(ctx, true));
        hdr.setPadding(0, 0, 0, ThemeTokens.dp(ctx, 4));
        box.addView(hdr);

        TextView bodyTv = new TextView(ctx);
        bodyTv.setText(contentText);
        bodyTv.setTextColor(p.textPrimary);
        bodyTv.setTextSize(technicalBox ? 11.5f : 12.5f);
        bodyTv.setTypeface(ThemeTokens.uiFont(ctx, p, false));
        bodyTv.setLineSpacing(0f, 1.22f);
        box.addView(bodyTv);
        return box;
    }
}
