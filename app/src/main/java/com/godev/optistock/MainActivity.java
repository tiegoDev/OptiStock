package com.godev.optistock;

import android.animation.ValueAnimator;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import android.graphics.pdf.PdfDocument;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.provider.MediaStore;
import android.text.Editable;
import android.text.InputType;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.TextWatcher;
import android.text.style.ForegroundColorSpan;
import android.util.Base64;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.animation.LinearInterpolator;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.BaseAdapter;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import com.android.billingclient.api.AcknowledgePurchaseParams;
import com.android.billingclient.api.BillingClient;
import com.android.billingclient.api.BillingClientStateListener;
import com.android.billingclient.api.BillingFlowParams;
import com.android.billingclient.api.BillingResult;
import com.android.billingclient.api.PendingPurchasesParams;
import com.android.billingclient.api.ProductDetails;
import com.android.billingclient.api.Purchase;
import com.android.billingclient.api.PurchasesUpdatedListener;
import com.android.billingclient.api.QueryProductDetailsParams;
import com.android.billingclient.api.QueryPurchasesParams;
import com.google.mlkit.vision.barcode.common.Barcode;
import com.google.mlkit.vision.codescanner.GmsBarcodeScannerOptions;
import com.google.mlkit.vision.codescanner.GmsBarcodeScanning;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.io.OutputStreamWriter;
import java.io.PrintWriter;
import java.net.HttpURLConnection;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.Date;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import javax.net.ssl.SSLSocket;
import javax.net.ssl.SSLSocketFactory;

@SuppressWarnings("deprecation")
public class MainActivity extends AppCompatActivity {

    static class Product {
        String barcode, name, imagePath, stockName, category;
        int quantity;
        double price;
    }

    static class ReceiptItem {
        String barcode, name;
        int quantity;
        double unitPrice;
    }

    static class Movement {
        long timestamp;
        String type;
        String barcode;
        String productName;
        String category;
        int quantity;
        String stockName;
        double unitPrice;
    }

    static class SavedReceipt {
        long timestamp;
        String stockName;
        double totalAmount;
        double discountAmount;
        String receiptText;
        List<ReceiptItem> items = new ArrayList<>();
    }

    private final List<Product> inventory = new ArrayList<>();
    private final List<Product> filteredInventory = new ArrayList<>();
    private final List<String> stocksList = new ArrayList<>();
    private final List<String> categoriesList = new ArrayList<>();
    private final List<ReceiptItem> currentReceipt = new ArrayList<>();
    private final List<SavedReceipt> savedReceiptsHistory = new ArrayList<>();
    private final List<String> clientEmails = new ArrayList<>();
    private final List<Movement> movementsHistory = new ArrayList<>();
    private final Map<String, Bitmap> bitmapCache = new HashMap<>();

    private final List<String> pendingExportStocks = new ArrayList<>();
    private final List<String> pendingExportCats = new ArrayList<>();
    private int pendingReceiptsPeriod = 0;

    private String currentStock = "";
    private String selectedCategoryFilter = "ALL";
    private boolean onlyLowStockFilter = false;
    private int lowStockThreshold = 3;
    private int sortMode = 0; // 0 = Récents, 1 = Nom A-Z, 2 = Stock croissant
    private InventoryAdapter adapter;
    private SharedPreferences prefs;

    private boolean isDarkMode = true;
    private boolean usePrices = false;
    private boolean useScanner = true;
    private String langPref = "SYS";
    private String currencySymbol = "€";
    private String searchQuery = "";
    private String smtpHost = "smtp.gmail.com";
    private String smtpPort = "587";
    private String senderEmail = "";
    private String senderAppPass = "";
    private String shopName = "";
    private String customLogoPath = "";
    private double lastExitTotal = 0.0;
    private double sessionExitTotal = 0.0;

    // Monétisation freemium : 15 produits et 1 stock gratuits, déblocage Pro via Google Play Billing v7
    private static final int FREE_MAX_PRODUCTS = 15;
    private static final int FREE_MAX_STOCKS = 1;
    private static final String SKU_PRO_LIFETIME = "optistock_lifetime_pro";
    private BillingClient billingClient;
    private ProductDetails proProductDetails;
    private String dynamicProPrice = "";

    private static final int REQ_EXPORT_STOCKS_PDF = 1001;
    private static final int REQ_TAKE_PHOTO = 1002;
    private static final int REQ_EXPORT_BACKUP = 1003;
    private static final int REQ_IMPORT_BACKUP = 1004;
    private static final int REQ_CREATE_SINGLE_RECEIPT_PDF = 1005;
    private static final int REQ_EXPORT_HISTORY_CSV = 1006;
    private static final int REQ_PICK_CUSTOM_LOGO = 1007;
    private static final int REQ_EXPORT_EXITS_PDF = 1008;
    private static final int REQ_EXPORT_RECEIPTS_PERIOD_PDF = 1009;
    private static final int REQ_IMPORT_CATALOG_CSV = 1010;
    private static final int REQ_EXPORT_SAMPLE_CSV = 1011;

    private ImageView currentPhotoPreview, optionsLogoPreview;
    private String tempPhotoPath = "";
    private String tempCustomLogoPath = "";
    private double pendingReceiptDiscountVal = 0.0;
    private boolean pendingReceiptDiscountPct = true;

    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private final Handler mainHandler = new Handler(Looper.getMainLooper());

    private LinearLayout rootLayout, headerCard, actionRowLayout, subHeaderLayout, statsRefsCard, statsUnitsCard, statsLowCard, emptyContainer, exitTotalBanner, bottomBarLayout;
    private TextView titleText, subtitleText, proBannerText, stockValueBanner, statsRefsValue, statsRefsLabel, statsUnitsValue, statsUnitsLabel, statsLowValue, statsLowLabel, emptyText, exitTotalText;
    private ImageView headerLogo, emptyLogo;
    private EditText searchInput;
    private Button btnSort, btnEntry, btnExit, btnHistory, btnExport, btnOptions, btnStockSelector, btnCatFilter, btnOpenReceipt;
    private ListView listView;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        prefs = getSharedPreferences("OptiStockPrefs", MODE_PRIVATE);

        isDarkMode = prefs.getBoolean("darkMode", true);
        usePrices = prefs.getBoolean("usePrices", false);
        useScanner = prefs.getBoolean("useScanner", true);
        lowStockThreshold = prefs.getInt("lowStockThreshold", 3);
        langPref = prefs.getString("langPref", "SYS");
        currencySymbol = prefs.getString("currencySymbol", "€");
        sortMode = prefs.getInt("sortMode", 0);
        smtpHost = prefs.getString("smtpHost", "smtp.gmail.com");
        smtpPort = prefs.getString("smtpPort", "587");
        senderEmail = prefs.getString("senderEmail", "");
        senderAppPass = prefs.getString("senderAppPass", "");
        shopName = prefs.getString("shopName", "");
        customLogoPath = prefs.getString("customLogoPath", "");

        styleSystemBars();
        initBilling();
        loadData();
        showSplashScreen();
    }

    private void styleSystemBars() {
        try {
            Window window = getWindow();
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
                window.setStatusBarColor(Color.parseColor("#020617"));
                window.setNavigationBarColor(Color.parseColor("#020617"));
            }
        } catch (Exception ignored) {}
    }

    private boolean isProUnlocked() {
        boolean debugBypass = BuildConfig.DEBUG && prefs.getBoolean("debugProBypass", false);
        return prefs.getBoolean("isProUnlocked", false) || debugBypass;
    }

    // ==================== GOOGLE PLAY BILLING V7 ====================

    private void initBilling() {
        PurchasesUpdatedListener listener = (billingResult, purchases) -> {
            if (billingResult.getResponseCode() == BillingClient.BillingResponseCode.OK && purchases != null) {
                for (Purchase purchase : purchases) {
                    handlePurchase(purchase);
                }
            }
        };

        PendingPurchasesParams pendingParams = PendingPurchasesParams.newBuilder()
                .enableOneTimeProducts()
                .build();

        billingClient = BillingClient.newBuilder(this)
                .setListener(listener)
                .enablePendingPurchases(pendingParams)
                .build();

        billingClient.startConnection(new BillingClientStateListener() {
            @Override
            public void onBillingSetupFinished(BillingResult billingResult) {
                if (billingResult.getResponseCode() == BillingClient.BillingResponseCode.OK) {
                    queryProProductDetails();
                    checkExistingPurchases();
                }
            }
            @Override
            public void onBillingServiceDisconnected() {}
        });
    }

    private void queryProProductDetails() {
        if (billingClient == null || !billingClient.isReady()) return;
        QueryProductDetailsParams.Product product = QueryProductDetailsParams.Product.newBuilder()
                .setProductId(SKU_PRO_LIFETIME)
                .setProductType(BillingClient.ProductType.INAPP)
                .build();
        QueryProductDetailsParams params = QueryProductDetailsParams.newBuilder()
                .setProductList(Collections.singletonList(product))
                .build();
        billingClient.queryProductDetailsAsync(params, (billingResult, productDetailsList) -> {
            if (billingResult.getResponseCode() == BillingClient.BillingResponseCode.OK && productDetailsList != null && !productDetailsList.isEmpty()) {
                proProductDetails = productDetailsList.get(0);
                if (proProductDetails.getOneTimePurchaseOfferDetails() != null) {
                    dynamicProPrice = proProductDetails.getOneTimePurchaseOfferDetails().getFormattedPrice();
                }
            }
        });
    }

    private void checkExistingPurchases() {
        if (billingClient == null || !billingClient.isReady()) return;
        QueryPurchasesParams params = QueryPurchasesParams.newBuilder()
                .setProductType(BillingClient.ProductType.INAPP)
                .build();
        billingClient.queryPurchasesAsync(params, (billingResult, purchases) -> {
            if (billingResult.getResponseCode() == BillingClient.BillingResponseCode.OK && purchases != null) {
                for (Purchase p : purchases) {
                    handlePurchase(p);
                }
            }
        });
    }

    private void handlePurchase(Purchase purchase) {
        if (purchase.getProducts().contains(SKU_PRO_LIFETIME) && purchase.getPurchaseState() == Purchase.PurchaseState.PURCHASED) {
            if (!purchase.isAcknowledged()) {
                AcknowledgePurchaseParams ackParams = AcknowledgePurchaseParams.newBuilder()
                        .setPurchaseToken(purchase.getPurchaseToken())
                        .build();
                billingClient.acknowledgePurchase(ackParams, result -> {});
            }
            prefs.edit().putBoolean("isProUnlocked", true).apply();
            mainHandler.post(() -> {
                Toast.makeText(MainActivity.this, tr("pro_unlocked_toast"), Toast.LENGTH_LONG).show();
                applyThemeAndLang();
            });
        }
    }

    private void launchProPurchaseFlow() {
        if (billingClient != null && billingClient.isReady() && proProductDetails != null) {
            BillingFlowParams.ProductDetailsParams pdParams = BillingFlowParams.ProductDetailsParams.newBuilder()
                    .setProductDetails(proProductDetails)
                    .build();
            BillingFlowParams flowParams = BillingFlowParams.newBuilder()
                    .setProductDetailsParamsList(Collections.singletonList(pdParams))
                    .build();
            billingClient.launchBillingFlow(this, flowParams);
        } else {
            Toast.makeText(this, tr("billing_pending_msg"), Toast.LENGTH_LONG).show();
            if (billingClient != null && billingClient.isReady()) {
                queryProProductDetails();
                checkExistingPurchases();
            }
        }
    }

    private void showUpgradeProDialog(String reasonMsg) {
        if (isProUnlocked()) {
            Toast.makeText(this, "⭐ " + tr("pro_version_badge"), Toast.LENGTH_SHORT).show();
            return;
        }
        ScrollView scroll = new ScrollView(this);
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(Gravity.CENTER_HORIZONTAL);
        scroll.addView(box);

        if (reasonMsg != null && !reasonMsg.isEmpty()) {
            TextView reasonTv = new TextView(this);
            reasonTv.setText(reasonMsg);
            reasonTv.setTextColor(Color.parseColor("#FDE68A"));
            reasonTv.setTextSize(13);
            reasonTv.setTypeface(null, Typeface.BOLD);
            reasonTv.setGravity(Gravity.CENTER);
            reasonTv.setPadding(dp(12), dp(10), dp(12), dp(10));
            reasonTv.setBackground(createGradientBg(Color.parseColor("#78350F"), Color.parseColor("#451A03"), dp(12), dp(1.5f), Color.parseColor("#F59E0B")));
            LinearLayout.LayoutParams rLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            rLp.setMargins(0, 0, 0, dp(12));
            box.addView(reasonTv, rLp);
        }

        TextView badge = new TextView(this);
        badge.setText(tr("pro_offer_badge"));
        badge.setTextColor(Color.parseColor("#020617"));
        badge.setTextSize(12);
        badge.setTypeface(null, Typeface.BOLD);
        badge.setPadding(dp(14), dp(5), dp(14), dp(5));
        badge.setBackground(createGradientBg(Color.parseColor("#38BDF8"), Color.parseColor("#0EA5E9"), dp(10), 0, 0));
        box.addView(badge);

        if (dynamicProPrice != null && !dynamicProPrice.isEmpty()) {
            TextView priceTv = new TextView(this);
            priceTv.setText(dynamicProPrice);
            priceTv.setTextColor(Color.WHITE);
            priceTv.setTextSize(30);
            priceTv.setTypeface(null, Typeface.BOLD);
            priceTv.setPadding(0, dp(10), 0, dp(2));
            box.addView(priceTv);
        }

        TextView oneTimeTv = new TextView(this);
        oneTimeTv.setText(tr("one_time_label"));
        oneTimeTv.setTextColor(Color.parseColor("#34D399"));
        oneTimeTv.setTextSize(13);
        oneTimeTv.setTypeface(null, Typeface.BOLD);
        oneTimeTv.setPadding(0, dp(6), 0, dp(12));
        box.addView(oneTimeTv);

        TextView perksTv = new TextView(this);
        perksTv.setText(tr("pro_perks_list"));
        perksTv.setTextColor(Color.parseColor("#E2E8F0"));
        perksTv.setTextSize(13);
        perksTv.setLineSpacing(dp(4), 1f);
        box.addView(perksTv);

        String buyLabel = (dynamicProPrice != null && !dynamicProPrice.isEmpty())
                ? "🔓 " + tr("unlock_pro_short") + " (" + dynamicProPrice + ")"
                : "🔓 " + tr("unlock_pro_short");

        createStudioDialog(
                "⭐ OptiStock Pro",
                scroll,
                buyLabel,
                this::launchProPurchaseFlow,
                tr("restore_btn"),
                () -> {
                    checkExistingPurchases();
                    Toast.makeText(this, tr("checking_purchases"), Toast.LENGTH_SHORT).show();
                },
                tr("cancel")
        ).show();
    }

    // ==================== DESIGN 3D RELIEF & COMPOSANTS STUDIO ====================

    private Drawable create3DButtonBg(int topColor, int bottomColor, int baseShadowColor, int highlightStrokeColor, int radiusPx) {
        GradientDrawable baseLayer = new GradientDrawable();
        baseLayer.setColor(baseShadowColor);
        baseLayer.setCornerRadius(radiusPx);

        GradientDrawable faceLayer = new GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{topColor, bottomColor}
        );
        faceLayer.setCornerRadius(radiusPx);
        faceLayer.setStroke(dp(1.5f), highlightStrokeColor);

        LayerDrawable layerDrawable = new LayerDrawable(new Drawable[]{baseLayer, faceLayer});
        layerDrawable.setLayerInset(0, 0, dp(3), 0, 0);
        layerDrawable.setLayerInset(1, 0, 0, 0, dp(4));
        return layerDrawable;
    }

    private GradientDrawable createGradientBg(int colorStart, int colorEnd, int radiusPx, int strokeWidthPx, int strokeColor) {
        GradientDrawable gd = new GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                new int[]{colorStart, colorEnd}
        );
        gd.setCornerRadius(radiusPx);
        if (strokeWidthPx > 0) gd.setStroke(strokeWidthPx, strokeColor);
        return gd;
    }

    private GradientDrawable createRoundedBg(int color, int radiusPx) {
        GradientDrawable gd = new GradientDrawable();
        gd.setColor(color);
        gd.setCornerRadius(radiusPx);
        return gd;
    }

    private GradientDrawable createRoundedBg(int color, int radiusPx, int strokeWidthPx, int strokeColor) {
        GradientDrawable gd = new GradientDrawable();
        gd.setColor(color);
        gd.setCornerRadius(radiusPx);
        gd.setStroke(strokeWidthPx, strokeColor);
        return gd;
    }

    private void elevate(View v, int dpVal) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            v.setElevation(dp(dpVal));
        }
    }

    private EditText createStyledInput(String hint, String initialText) {
        EditText ed = new EditText(this);
        ed.setHint(hint);
        ed.setText(initialText != null ? initialText : "");
        ed.setTextColor(Color.parseColor("#F8FAFC"));
        ed.setHintTextColor(Color.parseColor("#64748B"));
        ed.setTextSize(14);
        ed.setPadding(dp(14), dp(11), dp(14), dp(11));
        ed.setBackground(createRoundedBg(Color.parseColor("#091326"), dp(12), dp(1.5f), Color.parseColor("#2563EB")));
        return ed;
    }

    private ArrayAdapter<String> createStyledSpinnerAdapter(List<String> items) {
        return new ArrayAdapter<String>(this, android.R.layout.simple_spinner_item, items) {
            @Override
            public View getView(int position, View convertView, ViewGroup parent) {
                TextView tv = (TextView) super.getView(position, convertView, parent);
                tv.setTextColor(Color.WHITE);
                tv.setTextSize(14);
                tv.setTypeface(null, Typeface.BOLD);
                tv.setPadding(dp(12), dp(10), dp(12), dp(10));
                return tv;
            }

            @Override
            public View getDropDownView(int position, View convertView, ViewGroup parent) {
                TextView tv = (TextView) super.getDropDownView(position, convertView, parent);
                tv.setTextColor(Color.WHITE);
                tv.setBackgroundColor(Color.parseColor("#0F172A"));
                tv.setPadding(dp(16), dp(12), dp(16), dp(12));
                return tv;
            }
        };
    }

    private TextView createSectionLabel(String text) {
        TextView tv = new TextView(this);
        tv.setText(text);
        tv.setTextColor(Color.parseColor("#38BDF8"));
        tv.setTextSize(12.5f);
        tv.setTypeface(null, Typeface.BOLD);
        tv.setPadding(0, dp(12), 0, dp(6));
        return tv;
    }

    private Button createStudioButton(String text, int topCol, int botCol, int shadowCol, int highlightCol) {
        Button b = new Button(this);
        b.setText(text);
        b.setAllCaps(false);
        b.setTextColor(Color.WHITE);
        b.setTextSize(13);
        b.setTypeface(null, Typeface.BOLD);
        b.setPadding(dp(12), dp(6), dp(12), dp(10));
        b.setBackground(create3DButtonBg(topCol, botCol, shadowCol, highlightCol, dp(12)));
        elevate(b, 6);
        return b;
    }

    private AlertDialog createStudioDialog(String titleStr, View contentView, String posText, Runnable onPos, String neuText, Runnable onNeu, String negText) {
        AlertDialog dialog = new AlertDialog.Builder(this).create();

        LinearLayout outer = new LinearLayout(this);
        outer.setOrientation(LinearLayout.VERTICAL);
        outer.setPadding(dp(18), dp(16), dp(18), dp(16));
        outer.setBackground(createGradientBg(Color.parseColor("#0F172A"), Color.parseColor("#040B1C"), dp(22), dp(2), Color.parseColor("#38BDF8")));

        TextView titleTv = new TextView(this);
        titleTv.setText(titleStr);
        titleTv.setTextColor(Color.WHITE);
        titleTv.setTextSize(18);
        titleTv.setTypeface(null, Typeface.BOLD);
        titleTv.setPadding(0, 0, 0, dp(10));
        outer.addView(titleTv);

        View accentLine = new View(this);
        accentLine.setBackground(createGradientBg(Color.parseColor("#38BDF8"), Color.parseColor("#0F172A"), dp(2), 0, 0));
        LinearLayout.LayoutParams lineLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(2));
        lineLp.setMargins(0, 0, 0, dp(12));
        outer.addView(accentLine, lineLp);

        LinearLayout.LayoutParams contentLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f);
        outer.addView(contentView, contentLp);

        LinearLayout btnBar = new LinearLayout(this);
        btnBar.setOrientation(LinearLayout.HORIZONTAL);
        btnBar.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams barLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        barLp.setMargins(0, dp(14), 0, 0);

        if (neuText != null) {
            Button btnNeu = createStudioButton(neuText, Color.parseColor("#3B82F6"), Color.parseColor("#1D4ED8"), Color.parseColor("#1E3A8A"), Color.parseColor("#93C5FD"));
            btnNeu.setOnClickListener(v -> {
                dialog.dismiss();
                if (onNeu != null) onNeu.run();
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(44));
            lp.setMargins(0, 0, dp(8), 0);
            btnBar.addView(btnNeu, lp);
        }

        if (negText != null) {
            Button btnNeg = createStudioButton(negText, Color.parseColor("#475569"), Color.parseColor("#334155"), Color.parseColor("#0F172A"), Color.parseColor("#94A3B8"));
            btnNeg.setOnClickListener(v -> dialog.dismiss());
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(44));
            lp.setMargins(0, 0, dp(8), 0);
            btnBar.addView(btnNeg, lp);
        }

        if (posText != null) {
            boolean isDanger = posText.contains("🔴");
            int cTop = isDanger ? Color.parseColor("#EF4444") : Color.parseColor("#10B981");
            int cBot = isDanger ? Color.parseColor("#DC2626") : Color.parseColor("#059669");
            int cShad = isDanger ? Color.parseColor("#7F1D1D") : Color.parseColor("#064E3B");
            int cHigh = isDanger ? Color.parseColor("#FCA5A5") : Color.parseColor("#6EE7B7");
            Button btnPos = createStudioButton(posText, cTop, cBot, cShad, cHigh);
            btnPos.setOnClickListener(v -> {
                dialog.dismiss();
                if (onPos != null) onPos.run();
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(44));
            btnBar.addView(btnPos, lp);
        }

        outer.addView(btnBar, barLp);
        dialog.setView(outer);
        dialog.setOnShowListener(d -> {
            if (dialog.getWindow() != null) {
                dialog.getWindow().setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            }
        });
        return dialog;
    }

    private void loadAppLogoInto(ImageView imgView) {
        int resId = getResources().getIdentifier("splash_logo", "drawable", getPackageName());
        if (resId != 0) {
            imgView.setImageResource(resId);
        } else {
            imgView.setImageResource(android.R.drawable.ic_menu_gallery);
        }
    }

    private void loadHeaderBrandLogoInto(ImageView imgView) {
        Bitmap userBmp = getUserCompanyLogoBitmap();
        if (userBmp != null) {
            imgView.setImageBitmap(userBmp);
        } else {
            loadAppLogoInto(imgView);
        }
    }

    private Bitmap getUserCompanyLogoBitmap() {
        if (customLogoPath != null && !customLogoPath.isEmpty()) {
            return loadBitmapFromInternalStorage(customLogoPath);
        }
        return null;
    }

    private String fmtMoney(double amount) {
        return String.format(Locale.getDefault(), "%.2f %s", amount, currencySymbol);
    }

    private void showSplashScreen() {
        LinearLayout splashRoot = new LinearLayout(this);
        splashRoot.setOrientation(LinearLayout.VERTICAL);
        splashRoot.setGravity(Gravity.CENTER_HORIZONTAL);
        splashRoot.setBackground(createGradientBg(Color.parseColor("#020617"), Color.parseColor("#0A192F"), 0, 0, 0));
        splashRoot.setPadding(dp(20), dp(32), dp(20), dp(24));
        splashRoot.addView(new View(this), new LinearLayout.LayoutParams(1, 0, 0.28f));

        ImageView logoView = new ImageView(this);
        logoView.setScaleType(ImageView.ScaleType.FIT_CENTER);
        loadAppLogoInto(logoView);

        LinearLayout.LayoutParams logoLp = new LinearLayout.LayoutParams(dp(290), dp(290));
        logoLp.gravity = Gravity.CENTER;
        splashRoot.addView(logoView, logoLp);

        BarcodeLaserView laserView = new BarcodeLaserView(this);
        LinearLayout.LayoutParams laserLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(85));
        laserLp.setMargins(dp(16), dp(24), dp(16), dp(16));
        splashRoot.addView(laserView, laserLp);

        splashRoot.addView(new View(this), new LinearLayout.LayoutParams(1, 0, 0.72f));

        TextView footerTv = new TextView(this);
        footerTv.setText("Développé par GoDev");
        footerTv.setTextColor(Color.parseColor("#38BDF8"));
        footerTv.setTextSize(14);
        footerTv.setTypeface(null, Typeface.BOLD);
        footerTv.setGravity(Gravity.CENTER);
        splashRoot.addView(footerTv);

        setContentView(splashRoot);

        ValueAnimator anim = ValueAnimator.ofFloat(0f, 1f);
        anim.setDuration(2800);
        anim.setInterpolator(new LinearInterpolator());
        anim.addUpdateListener(animation -> laserView.setProgress((float) animation.getAnimatedValue()));
        anim.start();

        mainHandler.postDelayed(() -> {
            buildMainUI();
            applyThemeAndLang();
        }, 2950);
    }

    private class BarcodeLaserView extends View {
        private float progress = 0f;
        private final Paint barPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint bgBarPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint laserPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint glowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint framePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint whiteDot = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final int[] barPattern = {3,2,5,2,2,4,6,2,3,3,2,5,2,2,4,3,6,2,2,4,3,2,5,3,2,4,2,6,3,2,4,2,5,2,3,4,2,3,5,2,4,2,3,5,2,2,6,3,2,4,3,2};

        public BarcodeLaserView(Context context) {
            super(context);
            barPaint.setColor(Color.WHITE);
            bgBarPaint.setColor(Color.parseColor("#1E293B"));
            laserPaint.setColor(Color.parseColor("#FF1E1E"));
            laserPaint.setStrokeWidth(dp(3));
            glowPaint.setColor(Color.parseColor("#66FF0000"));
            glowPaint.setStrokeWidth(dp(12));
            framePaint.setColor(Color.parseColor("#0EA5E9"));
            framePaint.setStyle(Paint.Style.STROKE);
            framePaint.setStrokeWidth(dp(2));
            textPaint.setColor(Color.parseColor("#94A3B8"));
            textPaint.setTextSize(dp(12));
            textPaint.setTextAlign(Paint.Align.CENTER);
            textPaint.setTypeface(Typeface.MONOSPACE);
            whiteDot.setColor(Color.WHITE);
        }

        public void setProgress(float p) {
            this.progress = p;
            invalidate();
        }

        @Override
        protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            int w = getWidth(), h = getHeight(), padX = dp(20), padY = dp(10), barBottom = h - dp(24);
            canvas.drawRoundRect(new RectF(padX - dp(8), padY - dp(4), w - padX + dp(8), barBottom + dp(6)), dp(10), dp(10), framePaint);
            float usableWidth = w - 2f * padX, laserX = padX + usableWidth * progress;
            int totalUnits = 0;
            for (int u : barPattern) totalUnits += u;
            float unitW = usableWidth / totalUnits, curX = padX;
            for (int i = 0; i < barPattern.length; i++) {
                float bw = barPattern[i] * unitW;
                if (i % 2 == 0) {
                    canvas.drawRect(curX, padY + dp(4), curX + bw, barBottom - dp(2), bgBarPaint);
                    if (curX < laserX) canvas.drawRect(curX, padY + dp(4), Math.min(curX + bw, laserX), barBottom - dp(2), barPaint);
                }
                curX += bw;
            }
            canvas.drawLine(laserX, padY - dp(6), laserX, barBottom + dp(8), glowPaint);
            canvas.drawLine(laserX, padY - dp(6), laserX, barBottom + dp(8), laserPaint);
            canvas.drawCircle(laserX, (padY + barBottom) / 2f, dp(4), glowPaint);
            canvas.drawCircle(laserX, (padY + barBottom) / 2f, dp(2), whiteDot);
            canvas.drawText("INITIALISATION OPTISTOCK... " + (int)(progress * 100) + "%", w / 2f, h - dp(4), textPaint);
        }
    }

    private String tr(String key) {
        Map<String, String[]> dict = new HashMap<>();
        dict.put("app_sub", new String[]{"GESTION DE STOCK PRO", "PRO INVENTORY SUITE", "GESTIÓN DE STOCK PRO"});
        dict.put("refs", new String[]{"RÉFÉRENCES", "ITEMS", "REFERENCIAS"});
        dict.put("units", new String[]{"TOTAL UNITÉS", "TOTAL UNITS", "UNIDADES TOTALES"});
        dict.put("low_stock", new String[]{"⚠️ STOCK BAS", "⚠️ LOW STOCK", "⚠️ STOCK BAJO"});
        dict.put("btn_in", new String[]{"+ ENTRÉE", "+ STOCK IN", "+ ENTRADA"});
        dict.put("btn_out", new String[]{"- SORTIE", "- STOCK OUT", "- SALIDA"});
        dict.put("search", new String[]{"🔍 Rechercher un produit ou code...", "🔍 Search product or code...", "🔍 Buscar producto o código..."});
        dict.put("empty", new String[]{"Aucun produit dans cette vue.\nAppuyez sur + ENTRÉE en bas ou importez un CSV dans Options.", "No products in this view.\nTap + STOCK IN below or import a CSV in Settings.", "Sin productos en esta vista.\nToque + ENTRADA abajo o importe un CSV."});
        dict.put("fetching", new String[]{"Recherche du produit sur Internet...", "Searching product online...", "Buscando producto en línea..."});
        dict.put("entry_title", new String[]{"Entrée de stock", "Stock Entry", "Entrada de stock"});
        dict.put("exit_title", new String[]{"Sortie de stock", "Stock Exit", "Salida de stock"});
        dict.put("prod_name", new String[]{"Nom du produit", "Product Name", "Nombre del producto"});
        dict.put("code_opt_hint", new String[]{"Code ou Référence (optionnel, auto si vide)", "Barcode or Ref (optional, auto if empty)", "Código o Ref (opcional, auto si vacío)"});
        dict.put("qty_label", new String[]{"Quantité :", "Quantity:", "Cantidad:"});
        dict.put("price_label", new String[]{"Prix unitaire :", "Unit Price:", "Precio unitario:"});
        dict.put("category_label", new String[]{"Catégorie :", "Category:", "Categoría:"});
        dict.put("current_stock", new String[]{"En stock : ", "In stock: ", "En stock: "});
        dict.put("save", new String[]{"VALIDER", "SAVE", "GUARDAR"});
        dict.put("action_exit", new String[]{"🔴 SORTIE", "🔴 STOCK OUT", "🔴 SALIDA"});
        dict.put("action_entry", new String[]{"🟢 + ENTRÉE", "🟢 + STOCK IN", "🟢 + ENTRADA"});
        dict.put("transfer_btn", new String[]{"🔄 Transférer", "🔄 Transfer", "🔄 Transferir"});
        dict.put("cancel", new String[]{"Fermer", "Close", "Cerrar"});
        dict.put("delete", new String[]{"🗑️ Supprimer", "🗑️ Delete", "🗑️ Eliminar"});
        dict.put("manual_code", new String[]{"Saisie manuelle du code", "Manual Barcode", "Código manual"});
        dict.put("photo_btn", new String[]{"📷 Photo", "📷 Photo", "📷 Foto"});
        dict.put("hist_btn", new String[]{"📜 Historique", "📜 History", "📜 Historial"});
        dict.put("export_btn", new String[]{"📤 Exporter", "📤 Export", "📤 Exportar"});
        dict.put("pdf_ok", new String[]{"Document PDF généré avec succès !", "PDF document saved successfully!", "¡Documento PDF guardado con éxito!"});
        dict.put("unknown_prod", new String[]{"Nouveau produit", "New Product", "Nuevo producto"});
        dict.put("not_in_stock", new String[]{"Ce produit n'est pas dans ce stock !", "Product not in this stock!", "¡Producto no está en este stock!"});
        dict.put("all_cats", new String[]{"Toutes catégories", "All Categories", "Todas las categorías"});
        dict.put("uncategorized", new String[]{"Général", "General", "General"});
        dict.put("new_cat_opt", new String[]{"➕ Créer une nouvelle catégorie...", "➕ Create new category...", "➕ Crear nueva categoría..."});
        dict.put("new_cat_hint", new String[]{"Nom de la nouvelle catégorie", "New category name", "Nombre de la nueva categoría"});
        dict.put("new_stock_title", new String[]{"Nouveau Stock", "New Stock", "Nuevo Stock"});
        dict.put("new_stock_hint", new String[]{"Ex: Réserve B, Camion...", "Ex: Warehouse B...", "Ej: Almacén B..."});
        dict.put("options_title", new String[]{"⚙️ Options", "⚙️ Settings", "⚙️ Opciones"});
        dict.put("opt_lang", new String[]{"Langue de l'application :", "App Language:", "Idioma de la aplicación:"});
        dict.put("opt_currency", new String[]{"Devise (Prix, Tickets & PDF) :", "Currency (Prices, Receipts & PDF):", "Moneda (Precios, Tickets y PDF):"});
        dict.put("lang_sys", new String[]{"📱 Langue du téléphone", "📱 Phone Language", "📱 Idioma del teléfono"});
        dict.put("opt_dark", new String[]{"Mode sombre", "Dark mode", "Modo oscuro"});
        dict.put("opt_scanner", new String[]{"📷 Activer le scanner de code-barres", "📷 Enable barcode scanner", "📷 Activar escáner de código de barras"});
        dict.put("opt_prices", new String[]{"💶 Activer la gestion des prix & Ticket", "💶 Enable prices & Receipt", "💶 Activar precios y Ticket"});
        dict.put("opt_low_thresh", new String[]{"Seuil d'alerte stock bas (unités) :", "Low stock alert threshold (units):", "Umbral de alerta stock bajo (unidades):"});
        dict.put("exit_total_live", new String[]{"Total de cette sortie : ", "Total for this exit: ", "Total de esta salida: "});
        dict.put("exit_banner", new String[]{"🧾 Ticket (%1$d art.) : %2$s", "🧾 Receipt (%1$d it.) : %2$s", "🧾 Ticket (%1$d art.) : %2$s"});
        dict.put("btn_receipt_view", new String[]{"📧 Ticket / PDF", "📧 Receipt / PDF", "📧 Ticket / PDF"});
        dict.put("receipt_title", new String[]{"🧾 Ticket de Caisse", "🧾 Sales Receipt", "🧾 Ticket de Caja"});
        dict.put("discount_label", new String[]{"Remise :", "Discount:", "Descuento:"});
        dict.put("receipt_pdf_btn", new String[]{"📄 Ticket PDF", "📄 Receipt PDF", "📄 Ticket PDF"});
        dict.put("client_search_hint", new String[]{"🔍 Chercher ou saisir l'e-mail du client...", "🔍 Search or type customer email...", "🔍 Buscar o escribir email del cliente..."});
        dict.put("send_email_btn", new String[]{"📧 Envoyer par mail", "📧 Send by email", "📧 Enviar por correo"});
        dict.put("clear_receipt_btn", new String[]{"🗑️ Vider", "🗑️ Clear", "🗑️ Vaciar"});
        dict.put("opt_shop_name", new String[]{"Nom de votre entreprise (En-tête, Tickets & PDF) :", "Your Company Name (Header, Receipts & PDFs):", "Nombre de su empresa:"});
        dict.put("opt_custom_logo", new String[]{"Logo de votre entreprise (En-tête & PDF) :", "Your Company Logo (Header & PDFs):", "Logo de su empresa:"});
        dict.put("pick_logo_btn", new String[]{"🖼️ Choisir un logo", "🖼️ Choose a logo", "🖼️ Elegir un logo"});
        dict.put("opt_smtp_host", new String[]{"Serveur SMTP * :", "SMTP Server *:", "Servidor SMTP *:"});
        dict.put("opt_smtp_port", new String[]{"Port SMTP * :", "SMTP Port *:", "Puerto SMTP *:"});
        dict.put("opt_sender_email", new String[]{"Mon adresse e-mail liée (Expéditeur) * :", "My linked email address (Sender) *:", "Mi correo vinculado (Remitente) *:"});
        dict.put("opt_sender_pass", new String[]{"Mot de passe d'application SMTP * :", "SMTP App Password *:", "Contraseña de aplicación SMTP *:"});
        dict.put("smtp_help_note", new String[]{"* Marche à suivre pour l'envoi automatique Gmail :\n1. Ouvrez votre compte Google (myaccount.google.com) > Sécurité.\n2. Activez la « Validation en deux étapes ».\n3. Recherchez « Mots de passe des applications » et créez une clé nommée OptiStock.\n4. Copiez le code à 16 lettres ci-dessous (smtp.gmail.com | Port : 587).\n💡 Astuce : laissez le mot de passe vide pour ouvrir votre appli Mail habituelle.", "* Gmail automatic sending:\n1. Google Account > Security > 2-Step Verification.\n2. Create a 16-letter App Password and paste it below (smtp.gmail.com / 587).", "* Envío directo Gmail:\n1. Cuenta Google > Seguridad > Verificación en 2 pasos.\n2. Cree una contraseña de aplicación de 16 letras."});
        dict.put("email_sent_ok", new String[]{"✅ Ticket envoyé automatiquement au client !", "✅ Receipt automatically sent to customer!", "✅ ¡Ticket enviado automáticamente al cliente!"});
        dict.put("email_invalid", new String[]{"Veuillez saisir une adresse e-mail client valide.", "Please enter a valid customer email.", "Ingrese un correo electrónico válido."});
        dict.put("saved_clients_label", new String[]{"👥 Registre clients (touchez pour sélectionner) :", "👥 Customer registry (tap to select):", "👥 Registro de clientes (toque para elegir):"});
        dict.put("tap_product_for_exit", new String[]{"👆 Cliquez sur un produit de la liste pour choisir la quantité et valider la sortie.", "👆 Tap a product in the list to choose quantity and confirm stock out.", "👆 Toque un producto en la lista para elegir la cantidad y validar la salida."});
        dict.put("csv_import_section", new String[]{"📊 Import rapide de catalogue (CSV / Excel) :", "📊 Fast Catalog Import (CSV / Excel):", "📊 Importación rápida de catálogo (CSV / Excel):"});
        dict.put("csv_import_btn", new String[]{"📥 Importer un fichier CSV (Catalogue)", "📥 Import CSV File (Catalog)", "📥 Importar archivo CSV (Catálogo)"});
        dict.put("csv_sample_btn", new String[]{"📄 Télécharger un modèle CSV vierge", "📄 Download blank CSV template", "📄 Descargar plantilla CSV vacía"});
        dict.put("backup_section", new String[]{"💾 Sauvegarde & Restauration complète :", "💾 Full Data Backup & Restore:", "💾 Copia de seguridad y Restauración:"});
        dict.put("backup_export_btn", new String[]{"📤 Exporter sauvegarde (.json)", "📤 Export backup (.json)", "📤 Exportar copia (.json)"});
        dict.put("backup_import_btn", new String[]{"📥 Restaurer sauvegarde (.json)", "📥 Restore backup (.json)", "📥 Restaurar copia (.json)"});
        dict.put("backup_ok", new String[]{"✅ Sauvegarde exportée avec succès !", "✅ Backup exported successfully!", "✅ ¡Copia exportada con éxito!"});
        dict.put("restore_ok", new String[]{"✅ Données restaurées avec succès !", "✅ Data restored successfully!", "✅ ¡Datos restaurados con éxito!"});
        dict.put("history_title", new String[]{"📜 Historique des mouvements", "📜 Movement History", "📜 Historial de movimientos"});
        dict.put("history_empty", new String[]{"Aucun mouvement enregistré pour le moment.", "No movements recorded yet.", "Sin movimientos registrados aún."});
        dict.put("history_csv_btn", new String[]{"📊 Exporter CSV", "📊 Export CSV", "📊 Exportar CSV"});
        dict.put("history_clear_btn", new String[]{"🗑️ Effacer", "🗑️ Clear", "🗑️ Borrar"});
        dict.put("csv_ok", new String[]{"✅ Fichier CSV enregistré avec succès !", "✅ CSV file saved successfully!", "✅ ¡Archivo CSV guardado con éxito!"});
        dict.put("free_banner_fmt", new String[]{"🎁 Version Gratuite (%1$d/%2$d produits)  •  Passer en Pro", "🎁 Free Version (%1$d/%2$d items)  •  Upgrade to Pro", "🎁 Versión Gratis (%1$d/%2$d prod.)  •  Pasar a Pro"});
        dict.put("pro_version_badge", new String[]{"⭐ Version Pro", "⭐ Pro Version", "⭐ Versión Pro"});
        dict.put("pro_offer_badge", new String[]{"🚀 LICENCE À VIE OPTISTOCK PRO", "🚀 OPTISTOCK PRO LIFETIME LICENSE", "🚀 LICENCIA DE POR VIDA OPTISTOCK PRO"});
        dict.put("one_time_label", new String[]{"Achat unique • Aucun abonnement", "One-time purchase • No subscription", "Compra única • Sin suscripción"});
        dict.put("pro_perks_list", new String[]{"✓ Produits & références illimités\n✓ Multi-stocks illimités + Transfert rapide entre stocks\n✓ Import catalogue CSV / Excel illimité\n✓ Tickets de caisse PDF, Remises & Envoi e-mail\n✓ 100 % Hors-ligne & Mises à jour incluses", "✓ Unlimited products & SKUs\n✓ Unlimited multi-stocks + Fast stock transfer\n✓ Unlimited CSV / Excel catalog import\n✓ PDF receipts, Discounts & Email dispatch\n✓ 100% Offline & Updates included", "✓ Productos ilimitados\n✓ Multi-stocks ilimitados + Transferencia rápida\n✓ Importación CSV / Excel ilimitada\n✓ Tickets PDF, Descuentos y Envío email"});
        dict.put("unlock_pro_short", new String[]{"Débloquer à vie", "Unlock Lifetime", "Desbloquear de por vida"});
        dict.put("restore_btn", new String[]{"🔄 Restaurer", "🔄 Restore", "🔄 Restaurar"});
        dict.put("checking_purchases", new String[]{"Vérification des achats Google Play...", "Checking Google Play purchases...", "Verificando compras de Google Play..."});
        dict.put("pro_unlocked_toast", new String[]{"⭐ Merci ! OptiStock Pro est débloqué à vie.", "⭐ Thank you! OptiStock Pro is unlocked for life.", "⭐ ¡Gracias! OptiStock Pro desbloqueado de por vida."});
        dict.put("billing_pending_msg", new String[]{"Connexion à Google Play en cours. Assurez-vous que l'application est installée via Google Play.", "Connecting to Google Play...", "Conectando a Google Play..."});
        dict.put("limit_prod_msg", new String[]{"Limite de la version gratuite atteinte (15 produits).\nDébloquez OptiStock Pro pour gérer un nombre illimité d'articles !", "Free version limit reached (15 products).\nUnlock OptiStock Pro for unlimited items!", "Límite de la versión gratuita alcanzado (15 productos).\n¡Desbloquea OptiStock Pro!"});
        dict.put("limit_stock_msg", new String[]{"Le multi-stocks et les transferts entre stocks sont réservés à OptiStock Pro.", "Multi-stocks and stock transfers require OptiStock Pro.", "Multi-stocks y transferencias requieren OptiStock Pro."});

        String eff = langPref.equals("SYS") ? Locale.getDefault().getLanguage().toLowerCase() : langPref;
        int idx = eff.startsWith("en") ? 1 : (eff.startsWith("es") ? 2 : 0);
        return dict.containsKey(key) ? dict.get(key)[idx] : key;
    }

    // ==================== CONSTRUCTION DE L'INTERFACE PRINCIPALE ====================

    private void buildMainUI() {
        rootLayout = new LinearLayout(this);
        rootLayout.setOrientation(LinearLayout.VERTICAL);
        rootLayout.setPadding(dp(12), dp(10), dp(12), dp(10));

        // 0. BANDEAU STATUT (GRATUIT X/15 OU VERSION PRO)
        proBannerText = new TextView(this);
        proBannerText.setTextSize(12);
        proBannerText.setTypeface(null, Typeface.BOLD);
        proBannerText.setGravity(Gravity.CENTER);
        proBannerText.setPadding(dp(12), dp(7), dp(12), dp(7));
        proBannerText.setOnClickListener(v -> showUpgradeProDialog(null));
        if (BuildConfig.DEBUG) {
            proBannerText.setOnLongClickListener(v -> {
                boolean cur = prefs.getBoolean("debugProBypass", false);
                prefs.edit().putBoolean("debugProBypass", !cur).apply();
                Toast.makeText(this, !cur ? "🔧 DEBUG : Mode Pro ACTIVÉ" : "🔧 DEBUG : Mode Gratuit (15 prod.)", Toast.LENGTH_SHORT).show();
                applyThemeAndLang();
                return true;
            });
        }
        elevate(proBannerText, 4);
        LinearLayout.LayoutParams trialLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        trialLp.setMargins(0, 0, 0, dp(8));
        rootLayout.addView(proBannerText, trialLp);

        // 1. CARTE D'EN-TÊTE
        headerCard = new LinearLayout(this);
        headerCard.setOrientation(LinearLayout.VERTICAL);
        headerCard.setPadding(dp(12), dp(10), dp(12), dp(12));
        elevate(headerCard, 6);
        LinearLayout.LayoutParams hCardLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        hCardLp.setMargins(0, 0, 0, dp(8));

        LinearLayout topBrandRow = new LinearLayout(this);
        topBrandRow.setOrientation(LinearLayout.HORIZONTAL);
        topBrandRow.setGravity(Gravity.CENTER_VERTICAL);

        headerLogo = new ImageView(this);
        headerLogo.setScaleType(ImageView.ScaleType.FIT_CENTER);
        loadHeaderBrandLogoInto(headerLogo);
        LinearLayout.LayoutParams logoLp = new LinearLayout.LayoutParams(dp(48), dp(48));
        logoLp.setMargins(0, 0, dp(12), 0);
        topBrandRow.addView(headerLogo, logoLp);

        LinearLayout titleCol = new LinearLayout(this);
        titleCol.setOrientation(LinearLayout.VERTICAL);

        titleText = new TextView(this);
        titleText.setTextSize(22);
        titleText.setTypeface(null, Typeface.BOLD);
        titleText.setSingleLine(true);
        titleCol.addView(titleText);

        subtitleText = new TextView(this);
        subtitleText.setTextSize(10);
        subtitleText.setTypeface(null, Typeface.BOLD);
        subtitleText.setLetterSpacing(0.12f);
        titleCol.addView(subtitleText);

        topBrandRow.addView(titleCol, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        headerCard.addView(topBrandRow);

        // 2. BARRE D'OUTILS 3D COLORÉE
        actionRowLayout = new LinearLayout(this);
        actionRowLayout.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams actRowLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        actRowLp.setMargins(0, dp(10), 0, 0);

        btnHistory = new Button(this);
        btnHistory.setTextSize(12);
        btnHistory.setAllCaps(false);
        btnHistory.setTypeface(null, Typeface.BOLD);
        btnHistory.setPadding(dp(4), dp(2), dp(4), dp(6));
        btnHistory.setOnClickListener(v -> showHistoryDialog());
        LinearLayout.LayoutParams histLp = new LinearLayout.LayoutParams(0, dp(42), 1f);
        histLp.setMargins(0, 0, dp(5), 0);
        actionRowLayout.addView(btnHistory, histLp);

        btnExport = new Button(this);
        btnExport.setTextSize(12);
        btnExport.setAllCaps(false);
        btnExport.setTypeface(null, Typeface.BOLD);
        btnExport.setPadding(dp(4), dp(2), dp(4), dp(6));
        btnExport.setOnClickListener(v -> showExportMenuDialog());
        LinearLayout.LayoutParams expLp = new LinearLayout.LayoutParams(0, dp(42), 1f);
        expLp.setMargins(dp(4), 0, dp(4), 0);
        actionRowLayout.addView(btnExport, expLp);

        btnOptions = new Button(this);
        btnOptions.setTextSize(12);
        btnOptions.setAllCaps(false);
        btnOptions.setTypeface(null, Typeface.BOLD);
        btnOptions.setPadding(dp(4), dp(2), dp(4), dp(6));
        btnOptions.setOnClickListener(v -> showOptionsDialog());
        LinearLayout.LayoutParams optLp = new LinearLayout.LayoutParams(0, dp(42), 1f);
        optLp.setMargins(dp(5), 0, 0, 0);
        actionRowLayout.addView(btnOptions, optLp);

        headerCard.addView(actionRowLayout, actRowLp);
        rootLayout.addView(headerCard, hCardLp);

        // 3. SÉLECTEURS STOCK & CATÉGORIE
        subHeaderLayout = new LinearLayout(this);
        subHeaderLayout.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams subLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        subLp.setMargins(0, 0, 0, dp(8));

        btnStockSelector = new Button(this);
        btnStockSelector.setAllCaps(false);
        btnStockSelector.setTextSize(13);
        btnStockSelector.setTypeface(null, Typeface.BOLD);
        btnStockSelector.setPadding(dp(10), dp(2), dp(10), dp(6));
        btnStockSelector.setOnClickListener(v -> showStockSelectorDialog());
        elevate(btnStockSelector, 5);
        LinearLayout.LayoutParams stBtnLp = new LinearLayout.LayoutParams(0, dp(44), 1.05f);
        stBtnLp.setMargins(0, 0, dp(5), 0);
        subHeaderLayout.addView(btnStockSelector, stBtnLp);

        btnCatFilter = new Button(this);
        btnCatFilter.setAllCaps(false);
        btnCatFilter.setTextSize(12);
        btnCatFilter.setTypeface(null, Typeface.BOLD);
        btnCatFilter.setPadding(dp(10), dp(2), dp(10), dp(6));
        btnCatFilter.setOnClickListener(v -> showCategorySelectorDialog());
        elevate(btnCatFilter, 5);
        LinearLayout.LayoutParams catBtnLp = new LinearLayout.LayoutParams(0, dp(44), 0.95f);
        catBtnLp.setMargins(dp(5), 0, 0, 0);
        subHeaderLayout.addView(btnCatFilter, catBtnLp);

        rootLayout.addView(subHeaderLayout, subLp);

        // 4. COMPTEURS KPI
        LinearLayout statsRow = new LinearLayout(this);
        statsRow.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams statsRowLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        statsRowLp.setMargins(0, 0, 0, dp(6));

        statsRefsCard = new LinearLayout(this);
        statsRefsCard.setOrientation(LinearLayout.VERTICAL);
        statsRefsCard.setGravity(Gravity.CENTER);
        statsRefsCard.setPadding(dp(8), dp(8), dp(8), dp(10));
        elevate(statsRefsCard, 5);
        statsRefsValue = new TextView(this);
        statsRefsValue.setTextSize(21);
        statsRefsValue.setTypeface(null, Typeface.BOLD);
        statsRefsLabel = new TextView(this);
        statsRefsLabel.setTextSize(9.5f);
        statsRefsLabel.setTypeface(null, Typeface.BOLD);
        statsRefsCard.addView(statsRefsValue);
        statsRefsCard.addView(statsRefsLabel);
        LinearLayout.LayoutParams refCardLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        refCardLp.setMargins(0, 0, dp(4), 0);
        statsRow.addView(statsRefsCard, refCardLp);

        statsUnitsCard = new LinearLayout(this);
        statsUnitsCard.setOrientation(LinearLayout.VERTICAL);
        statsUnitsCard.setGravity(Gravity.CENTER);
        statsUnitsCard.setPadding(dp(8), dp(8), dp(8), dp(10));
        elevate(statsUnitsCard, 5);
        statsUnitsValue = new TextView(this);
        statsUnitsValue.setTextSize(21);
        statsUnitsValue.setTypeface(null, Typeface.BOLD);
        statsUnitsLabel = new TextView(this);
        statsUnitsLabel.setTextSize(9.5f);
        statsUnitsLabel.setTypeface(null, Typeface.BOLD);
        statsUnitsCard.addView(statsUnitsValue);
        statsUnitsCard.addView(statsUnitsLabel);
        LinearLayout.LayoutParams unitCardLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        unitCardLp.setMargins(dp(4), 0, dp(4), 0);
        statsRow.addView(statsUnitsCard, unitCardLp);

        statsLowCard = new LinearLayout(this);
        statsLowCard.setOrientation(LinearLayout.VERTICAL);
        statsLowCard.setGravity(Gravity.CENTER);
        statsLowCard.setPadding(dp(8), dp(8), dp(8), dp(10));
        elevate(statsLowCard, 5);
        statsLowValue = new TextView(this);
        statsLowValue.setTextSize(21);
        statsLowValue.setTypeface(null, Typeface.BOLD);
        statsLowLabel = new TextView(this);
        statsLowLabel.setTextSize(9.5f);
        statsLowLabel.setTypeface(null, Typeface.BOLD);
        statsLowCard.addView(statsLowValue);
        statsLowCard.addView(statsLowLabel);
        statsLowCard.setOnClickListener(v -> {
            onlyLowStockFilter = !onlyLowStockFilter;
            applyThemeAndLang();
        });
        LinearLayout.LayoutParams lowCardLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        lowCardLp.setMargins(dp(4), 0, 0, 0);
        statsRow.addView(statsLowCard, lowCardLp);

        rootLayout.addView(statsRow, statsRowLp);

        // 4b. VALEUR TOTALE DU STOCK (visible si le mode Prix est activé)
        stockValueBanner = new TextView(this);
        stockValueBanner.setTextSize(12);
        stockValueBanner.setTypeface(null, Typeface.BOLD);
        stockValueBanner.setGravity(Gravity.CENTER);
        stockValueBanner.setPadding(dp(10), dp(5), dp(10), dp(5));
        LinearLayout.LayoutParams svLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        svLp.setMargins(0, 0, 0, dp(6));
        rootLayout.addView(stockValueBanner, svLp);

        // 5. BARRE DE RECHERCHE + BOUTON DE TRI RAPIDE
        LinearLayout searchRow = new LinearLayout(this);
        searchRow.setOrientation(LinearLayout.HORIZONTAL);
        searchRow.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams searchRowLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        searchRowLp.setMargins(0, 0, 0, dp(8));

        searchInput = new EditText(this);
        searchInput.setSingleLine(true);
        searchInput.setTextSize(14);
        searchInput.setPadding(dp(14), dp(10), dp(14), dp(10));
        elevate(searchInput, 3);
        searchInput.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
                searchQuery = s.toString().trim().toLowerCase();
                filterList();
            }
            @Override public void afterTextChanged(Editable s) {}
        });
        searchRow.addView(searchInput, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        btnSort = createStudioButton("⇅", Color.parseColor("#3B82F6"), Color.parseColor("#1D4ED8"), Color.parseColor("#1E3A8A"), Color.parseColor("#93C5FD"));
        btnSort.setTextSize(12);
        btnSort.setPadding(dp(8), dp(2), dp(8), dp(6));
        btnSort.setOnClickListener(v -> {
            sortMode = (sortMode + 1) % 3;
            prefs.edit().putInt("sortMode", sortMode).apply();
            String label = sortMode == 0 ? "🕒 Tri : Plus récents" : (sortMode == 1 ? "🔤 Tri : Nom (A-Z)" : "⚠️ Tri : Stock croissant");
            Toast.makeText(this, label, Toast.LENGTH_SHORT).show();
            updateSortButtonLabel();
            filterList();
        });
        LinearLayout.LayoutParams sortLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(42));
        sortLp.setMargins(dp(6), 0, 0, 0);
        searchRow.addView(btnSort, sortLp);

        rootLayout.addView(searchRow, searchRowLp);

        // 6. ZONE CENTRALE
        emptyContainer = new LinearLayout(this);
        emptyContainer.setOrientation(LinearLayout.VERTICAL);
        emptyContainer.setGravity(Gravity.CENTER);
        emptyLogo = new ImageView(this);
        emptyLogo.setScaleType(ImageView.ScaleType.FIT_CENTER);
        loadHeaderBrandLogoInto(emptyLogo);
        emptyLogo.setAlpha(0.28f);
        LinearLayout.LayoutParams emptyLogoLp = new LinearLayout.LayoutParams(dp(115), dp(115));
        emptyLogoLp.setMargins(0, 0, 0, dp(10));
        emptyContainer.addView(emptyLogo, emptyLogoLp);

        emptyText = new TextView(this);
        emptyText.setGravity(Gravity.CENTER);
        emptyText.setTextSize(14);
        emptyText.setPadding(dp(24), 0, dp(24), 0);
        emptyContainer.addView(emptyText);
        rootLayout.addView(emptyContainer, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        listView = new ListView(this);
        listView.setDivider(null);
        listView.setDividerHeight(dp(9));
        adapter = new InventoryAdapter();
        listView.setAdapter(adapter);
        rootLayout.addView(listView, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        // 7. BANDEAU TICKET EN COURS
        exitTotalBanner = new LinearLayout(this);
        exitTotalBanner.setOrientation(LinearLayout.HORIZONTAL);
        exitTotalBanner.setGravity(Gravity.CENTER_VERTICAL);
        exitTotalBanner.setPadding(dp(12), dp(8), dp(10), dp(8));
        elevate(exitTotalBanner, 6);
        LinearLayout.LayoutParams bannerLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        bannerLp.setMargins(0, dp(6), 0, dp(4));

        exitTotalText = new TextView(this);
        exitTotalText.setTextColor(Color.WHITE);
        exitTotalText.setTextSize(13);
        exitTotalText.setTypeface(null, Typeface.BOLD);
        exitTotalText.setOnClickListener(v -> showReceiptDialog());
        exitTotalBanner.addView(exitTotalText, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        btnOpenReceipt = createStudioButton(tr("btn_receipt_view"), Color.parseColor("#0EA5E9"), Color.parseColor("#0284C7"), Color.parseColor("#075985"), Color.parseColor("#7DD3FC"));
        btnOpenReceipt.setTextSize(12);
        btnOpenReceipt.setPadding(dp(10), dp(2), dp(10), dp(6));
        btnOpenReceipt.setOnClickListener(v -> showReceiptDialog());
        LinearLayout.LayoutParams openRecLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(36));
        openRecLp.setMargins(dp(6), 0, dp(6), 0);
        exitTotalBanner.addView(btnOpenReceipt, openRecLp);

        Button btnResetTotal = createStudioButton("↺", Color.parseColor("#EF4444"), Color.parseColor("#B91C1C"), Color.parseColor("#7F1D1D"), Color.parseColor("#FCA5A5"));
        btnResetTotal.setPadding(0, 0, 0, dp(4));
        btnResetTotal.setOnClickListener(v -> {
            archiveCurrentReceiptIfNotEmpty(0.0, true);
            currentReceipt.clear();
            lastExitTotal = 0.0;
            sessionExitTotal = 0.0;
            saveData();
            updateStats();
        });
        exitTotalBanner.addView(btnResetTotal, new LinearLayout.LayoutParams(dp(38), dp(36)));
        rootLayout.addView(exitTotalBanner, bannerLp);

        // 8. BARRE DU BAS : + ENTRÉE & - SORTIE
        bottomBarLayout = new LinearLayout(this);
        bottomBarLayout.setOrientation(LinearLayout.HORIZONTAL);
        bottomBarLayout.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams actParams = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        actParams.setMargins(0, dp(6), 0, dp(2));

        btnEntry = createStudioButton(tr("btn_in"), Color.parseColor("#10B981"), Color.parseColor("#059669"), Color.parseColor("#064E3B"), Color.parseColor("#6EE7B7"));
        btnEntry.setTextSize(16);
        btnEntry.setOnClickListener(v -> handleEntryAction());
        LinearLayout.LayoutParams btnInParams = new LinearLayout.LayoutParams(0, dp(54), 1f);
        btnInParams.setMargins(0, 0, dp(6), 0);
        bottomBarLayout.addView(btnEntry, btnInParams);

        btnExit = createStudioButton(tr("btn_out"), Color.parseColor("#EF4444"), Color.parseColor("#DC2626"), Color.parseColor("#7F1D1D"), Color.parseColor("#FCA5A5"));
        btnExit.setTextSize(16);
        btnExit.setOnClickListener(v -> handleExitAction());
        LinearLayout.LayoutParams btnOutParams = new LinearLayout.LayoutParams(0, dp(54), 1f);
        btnOutParams.setMargins(dp(6), 0, 0, 0);
        bottomBarLayout.addView(btnExit, btnOutParams);

        rootLayout.addView(bottomBarLayout, actParams);
        setContentView(rootLayout);
    }

    private void updateSortButtonLabel() {
        if (btnSort == null) return;
        btnSort.setText(sortMode == 0 ? "🕒" : (sortMode == 1 ? "A-Z" : "↑Qté"));
    }

    private void applyThemeAndLang() {
        int textColor = isDarkMode ? Color.parseColor("#F8FAFC") : Color.parseColor("#0F172A");
        int subTextColor = isDarkMode ? Color.parseColor("#94A3B8") : Color.parseColor("#475569");
        int cyanHighlight = isDarkMode ? Color.parseColor("#38BDF8") : Color.parseColor("#0284C7");

        if (isDarkMode) {
            rootLayout.setBackground(createGradientBg(Color.parseColor("#020617"), Color.parseColor("#0B1736"), 0, 0, 0));
            headerCard.setBackground(createGradientBg(Color.parseColor("#112240"), Color.parseColor("#091326"), dp(18), dp(1.5f), Color.parseColor("#2563EB")));
        } else {
            rootLayout.setBackgroundColor(Color.parseColor("#E2E8F0"));
            headerCard.setBackground(createGradientBg(Color.parseColor("#FFFFFF"), Color.parseColor("#F1F5F9"), dp(18), dp(1.5f), Color.parseColor("#94A3B8")));
        }

        loadHeaderBrandLogoInto(headerLogo);
        loadHeaderBrandLogoInto(emptyLogo);

        if (shopName != null && !shopName.trim().isEmpty()) {
            titleText.setText(shopName.trim());
            titleText.setTextColor(textColor);
            subtitleText.setText(isProUnlocked() ? "OPTISTOCK PRO" : "OPTISTOCK");
            subtitleText.setTextColor(cyanHighlight);
        } else {
            SpannableString styledTitle = new SpannableString(isProUnlocked() ? "OptiStock Pro" : "OptiStock");
            styledTitle.setSpan(new ForegroundColorSpan(textColor), 0, 4, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            styledTitle.setSpan(new ForegroundColorSpan(cyanHighlight), 4, styledTitle.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            titleText.setText(styledTitle);
            subtitleText.setText(tr("app_sub"));
            subtitleText.setTextColor(cyanHighlight);
        }

        if (isProUnlocked()) {
            proBannerText.setText(tr("pro_version_badge"));
            proBannerText.setTextColor(Color.WHITE);
            proBannerText.setBackground(create3DButtonBg(Color.parseColor("#10B981"), Color.parseColor("#059669"), Color.parseColor("#064E3B"), Color.parseColor("#6EE7B7"), dp(10)));
        } else {
            proBannerText.setText(String.format(Locale.getDefault(), tr("free_banner_fmt"), inventory.size(), FREE_MAX_PRODUCTS));
            proBannerText.setTextColor(Color.WHITE);
            proBannerText.setBackground(create3DButtonBg(Color.parseColor("#0284C7"), Color.parseColor("#0369A1"), Color.parseColor("#0C4A6E"), Color.parseColor("#7DD3FC"), dp(10)));
        }

        btnHistory.setText(tr("hist_btn"));
        btnHistory.setTextColor(Color.WHITE);
        btnHistory.setBackground(create3DButtonBg(Color.parseColor("#6366F1"), Color.parseColor("#4F46E5"), Color.parseColor("#312E81"), Color.parseColor("#A5B4FC"), dp(12)));

        btnExport.setText(tr("export_btn"));
        btnExport.setTextColor(Color.WHITE);
        btnExport.setBackground(create3DButtonBg(Color.parseColor("#0EA5E9"), Color.parseColor("#0284C7"), Color.parseColor("#075985"), Color.parseColor("#7DD3FC"), dp(12)));

        btnOptions.setText(tr("options_title"));
        btnOptions.setTextColor(Color.WHITE);
        btnOptions.setBackground(create3DButtonBg(Color.parseColor("#F59E0B"), Color.parseColor("#D97706"), Color.parseColor("#78350F"), Color.parseColor("#FDE68A"), dp(12)));

        btnStockSelector.setText("🏢 " + currentStock + " ▼");
        btnStockSelector.setTextColor(Color.WHITE);
        btnStockSelector.setBackground(create3DButtonBg(Color.parseColor("#2563EB"), Color.parseColor("#1D4ED8"), Color.parseColor("#1E3A8A"), Color.parseColor("#93C5FD"), dp(12)));

        String catLabel = selectedCategoryFilter.equals("ALL") ? tr("all_cats") : selectedCategoryFilter;
        btnCatFilter.setText("🏷️ " + catLabel + " ▼");
        btnCatFilter.setTextColor(Color.WHITE);
        btnCatFilter.setBackground(create3DButtonBg(Color.parseColor("#0D9488"), Color.parseColor("#0F766E"), Color.parseColor("#134E4A"), Color.parseColor("#5EEAD4"), dp(12)));

        statsRefsCard.setBackground(create3DButtonBg(Color.parseColor("#1E293B"), Color.parseColor("#0F172A"), Color.parseColor("#0284C7"), Color.parseColor("#38BDF8"), dp(14)));
        statsRefsValue.setTextColor(Color.parseColor("#38BDF8"));
        statsRefsLabel.setTextColor(Color.parseColor("#E2E8F0"));
        statsRefsLabel.setText(tr("refs"));

        statsUnitsCard.setBackground(create3DButtonBg(Color.parseColor("#1E293B"), Color.parseColor("#0F172A"), Color.parseColor("#059669"), Color.parseColor("#34D399"), dp(14)));
        statsUnitsValue.setTextColor(Color.parseColor("#34D399"));
        statsUnitsLabel.setTextColor(Color.parseColor("#E2E8F0"));
        statsUnitsLabel.setText(tr("units"));

        if (onlyLowStockFilter) {
            statsLowCard.setBackground(create3DButtonBg(Color.parseColor("#D97706"), Color.parseColor("#B45309"), Color.parseColor("#451A03"), Color.parseColor("#FDE68A"), dp(14)));
        } else {
            statsLowCard.setBackground(create3DButtonBg(Color.parseColor("#1E293B"), Color.parseColor("#0F172A"), Color.parseColor("#D97706"), Color.parseColor("#FBBF24"), dp(14)));
        }
        statsLowValue.setTextColor(Color.parseColor("#FBBF24"));
        statsLowLabel.setTextColor(Color.WHITE);
        statsLowLabel.setText(tr("low_stock"));

        stockValueBanner.setTextColor(Color.parseColor("#34D399"));
        stockValueBanner.setBackground(createRoundedBg(isDarkMode ? Color.parseColor("#091326") : Color.parseColor("#E0F2FE"), dp(10), dp(1), Color.parseColor("#059669")));

        updateSortButtonLabel();

        btnEntry.setText(tr("btn_in"));
        btnExit.setText(tr("btn_out"));
        btnOpenReceipt.setText(tr("btn_receipt_view"));

        searchInput.setHint(tr("search"));
        searchInput.setTextColor(textColor);
        searchInput.setHintTextColor(subTextColor);
        searchInput.setBackground(createRoundedBg(isDarkMode ? Color.parseColor("#0F172A") : Color.WHITE, dp(14), dp(1.5f), Color.parseColor("#38BDF8")));

        emptyText.setText(tr("empty"));
        emptyText.setTextColor(subTextColor);

        exitTotalBanner.setBackground(createGradientBg(Color.parseColor("#1E293B"), Color.parseColor("#0F172A"), dp(14), dp(1.5f), Color.parseColor("#38BDF8")));
        filterList();
    }

    // ==================== MENUS STOCK & CATÉGORIES ====================

    private void showStockSelectorDialog() {
        ScrollView scroll = new ScrollView(this);
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(box);

        AlertDialog[] holder = new AlertDialog[1];

        for (int i = 0; i < stocksList.size(); i++) {
            final String st = stocksList.get(i);
            boolean isCur = st.equals(currentStock);

            int countRefs = 0, countUnits = 0;
            for (Product p : inventory) {
                if (st.equals(p.stockName)) {
                    countRefs++;
                    countUnits += p.quantity;
                }
            }

            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(dp(14), dp(12), dp(14), dp(12));
            row.setBackground(createGradientBg(
                    isCur ? Color.parseColor("#1D4ED8") : Color.parseColor("#1E293B"),
                    isCur ? Color.parseColor("#1E3A8A") : Color.parseColor("#0F172A"),
                    dp(14), dp(isCur ? 2 : 1),
                    isCur ? Color.parseColor("#7DD3FC") : Color.parseColor("#334155")
            ));
            LinearLayout.LayoutParams rLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            rLp.setMargins(0, 0, 0, dp(8));

            LinearLayout left = new LinearLayout(this);
            left.setOrientation(LinearLayout.VERTICAL);

            TextView nameTv = new TextView(this);
            nameTv.setText((isCur ? "✅ " : "🏢 ") + st);
            nameTv.setTextColor(Color.WHITE);
            nameTv.setTextSize(15);
            nameTv.setTypeface(null, Typeface.BOLD);

            TextView subTv = new TextView(this);
            subTv.setText(countRefs + " réf.  •  " + countUnits + " unités");
            subTv.setTextColor(Color.parseColor("#CBD5E1"));
            subTv.setTextSize(12);

            left.addView(nameTv);
            left.addView(subTv);
            row.addView(left, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

            row.setOnClickListener(v -> {
                currentStock = st;
                prefs.edit().putString("currentStock", currentStock).apply();
                if (holder[0] != null) holder[0].dismiss();
                applyThemeAndLang();
            });

            box.addView(row, rLp);
        }

        holder[0] = createStudioDialog(
                "🏢 Choisir un Stock",
                scroll,
                "➕ Nouveau",
                () -> {
                    if (!isProUnlocked() && stocksList.size() >= FREE_MAX_STOCKS) {
                        showUpgradeProDialog(tr("limit_stock_msg"));
                    } else {
                        showCreateStockDialog();
                    }
                },
                stocksList.size() > 1 ? "🗑️ Suppr. actuel" : null,
                stocksList.size() > 1 ? this::deleteCurrentStock : null,
                tr("cancel")
        );
        holder[0].show();
    }

    private void showCategorySelectorDialog() {
        ScrollView scroll = new ScrollView(this);
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(box);

        AlertDialog[] holder = new AlertDialog[1];

        List<String> allOpts = new ArrayList<>();
        allOpts.add("ALL");
        allOpts.addAll(categoriesList);

        for (String cat : allOpts) {
            final boolean isAll = "ALL".equals(cat);
            final boolean isCur = selectedCategoryFilter.equals(cat);

            int countRefs = 0;
            for (Product p : inventory) {
                if (currentStock.equals(p.stockName) && (isAll || cat.equals(p.category))) {
                    countRefs++;
                }
            }

            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(dp(14), dp(11), dp(14), dp(11));
            row.setBackground(createGradientBg(
                    isCur ? Color.parseColor("#0F766E") : Color.parseColor("#1E293B"),
                    isCur ? Color.parseColor("#134E4A") : Color.parseColor("#0F172A"),
                    dp(14), dp(isCur ? 2 : 1),
                    isCur ? Color.parseColor("#5EEAD4") : Color.parseColor("#334155")
            ));
            LinearLayout.LayoutParams rLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            rLp.setMargins(0, 0, 0, dp(8));

            TextView nameTv = new TextView(this);
            String label = isAll ? tr("all_cats") : cat;
            nameTv.setText((isCur ? "✅ " : "🏷️ ") + label);
            nameTv.setTextColor(Color.WHITE);
            nameTv.setTextSize(14.5f);
            nameTv.setTypeface(null, Typeface.BOLD);
            row.addView(nameTv, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

            TextView badgeTv = new TextView(this);
            badgeTv.setText(String.valueOf(countRefs));
            badgeTv.setTextColor(Color.WHITE);
            badgeTv.setTextSize(12);
            badgeTv.setTypeface(null, Typeface.BOLD);
            badgeTv.setPadding(dp(10), dp(4), dp(10), dp(4));
            badgeTv.setBackground(createRoundedBg(Color.parseColor("#0284C7"), dp(8)));
            row.addView(badgeTv);

            row.setOnClickListener(v -> {
                selectedCategoryFilter = cat;
                if (holder[0] != null) holder[0].dismiss();
                applyThemeAndLang();
            });

            box.addView(row, rLp);
        }

        holder[0] = createStudioDialog(
                "🏷️ Filtrer par Catégorie",
                scroll,
                "➕ Nouvelle catégorie",
                this::showCreateCategoryDialog,
                null, null,
                tr("cancel")
        );
        holder[0].show();
    }

    // ==================== TRANSFERT RAPIDE ENTRE STOCKS ====================

    private void showTransferStockDialog(Product sourceProduct) {
        if (!isProUnlocked()) {
            showUpgradeProDialog(tr("limit_stock_msg"));
            return;
        }
        List<String> targetStocks = new ArrayList<>();
        for (String st : stocksList) {
            if (!st.equals(sourceProduct.stockName)) targetStocks.add(st);
        }
        if (targetStocks.isEmpty()) {
            Toast.makeText(this, "Créez d'abord un second stock pour effectuer un transfert.", Toast.LENGTH_LONG).show();
            return;
        }
        if (sourceProduct.quantity <= 0) {
            Toast.makeText(this, "Stock insuffisant pour transférer.", Toast.LENGTH_SHORT).show();
            return;
        }

        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);

        TextView infoTv = new TextView(this);
        infoTv.setText("📦 " + sourceProduct.name + "\nDisponible dans « " + sourceProduct.stockName + " » : " + sourceProduct.quantity);
        infoTv.setTextColor(Color.parseColor("#CBD5E1"));
        infoTv.setTextSize(13);
        box.addView(infoTv);

        box.addView(createSectionLabel("🎯 Stock de destination :"));
        Spinner destSpinner = new Spinner(this);
        destSpinner.setAdapter(createStyledSpinnerAdapter(targetStocks));
        destSpinner.setBackground(createRoundedBg(Color.parseColor("#091326"), dp(12), dp(1.5f), Color.parseColor("#2563EB")));
        box.addView(destSpinner);

        box.addView(createSectionLabel("Quantité à transférer :"));
        EditText qtyInput = createStyledInput("1", "1");
        qtyInput.setInputType(InputType.TYPE_CLASS_NUMBER);
        qtyInput.setGravity(Gravity.CENTER);
        qtyInput.setTextSize(18);
        box.addView(qtyInput);

        createStudioDialog(
                "🔄 Transférer vers un autre stock",
                box,
                "🔄 TRANSFÉRER",
                () -> {
                    int qty = 1;
                    try { qty = Integer.parseInt(qtyInput.getText().toString().trim()); } catch (Exception ignored) {}
                    qty = Math.max(1, Math.min(sourceProduct.quantity, qty));
                    String destStock = targetStocks.get(destSpinner.getSelectedItemPosition());

                    sourceProduct.quantity -= qty;
                    recordMovement("OUT", sourceProduct.barcode, sourceProduct.name + " (→ " + destStock + ")", sourceProduct.category, qty, sourceProduct.stockName, sourceProduct.price);

                    Product destProd = null;
                    for (Product p : inventory) {
                        if (destStock.equals(p.stockName) && p.barcode.equalsIgnoreCase(sourceProduct.barcode)) {
                            destProd = p;
                            break;
                        }
                    }
                    if (destProd != null) {
                        destProd.quantity += qty;
                    } else {
                        Product copy = new Product();
                        copy.barcode = sourceProduct.barcode;
                        copy.name = sourceProduct.name;
                        copy.imagePath = sourceProduct.imagePath;
                        copy.category = sourceProduct.category;
                        copy.price = sourceProduct.price;
                        copy.stockName = destStock;
                        copy.quantity = qty;
                        inventory.add(0, copy);
                    }
                    recordMovement("IN", sourceProduct.barcode, sourceProduct.name + " (← " + sourceProduct.stockName + ")", sourceProduct.category, qty, destStock, sourceProduct.price);
                    saveData();
                    applyThemeAndLang();
                    Toast.makeText(this, "✅ " + qty + " unité(s) transférée(s) vers " + destStock, Toast.LENGTH_LONG).show();
                },
                null, null, tr("cancel")
        ).show();
    }

    // ==================== MENU D'EXPORTATION ====================

    private void showExportMenuDialog() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);

        AlertDialog[] holder = new AlertDialog[1];

        Button bStocks = createStudioButton("📦 Exporter les stocks (PDF)", Color.parseColor("#0EA5E9"), Color.parseColor("#0284C7"), Color.parseColor("#075985"), Color.parseColor("#7DD3FC"));
        bStocks.setTextSize(14);
        bStocks.setOnClickListener(v -> {
            if (holder[0] != null) holder[0].dismiss();
            showExportStocksOrExitsDialog(true);
        });
        LinearLayout.LayoutParams lp1 = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(52));
        lp1.setMargins(0, 0, 0, dp(10));
        box.addView(bStocks, lp1);

        Button bExits = createStudioButton("🔴 Exporter les sorties (PDF)", Color.parseColor("#EF4444"), Color.parseColor("#DC2626"), Color.parseColor("#7F1D1D"), Color.parseColor("#FCA5A5"));
        bExits.setTextSize(14);
        bExits.setOnClickListener(v -> {
            if (holder[0] != null) holder[0].dismiss();
            showExportStocksOrExitsDialog(false);
        });
        LinearLayout.LayoutParams lp2 = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(52));
        lp2.setMargins(0, 0, 0, dp(10));
        box.addView(bExits, lp2);

        Button bReceipts = createStudioButton("🧾 Exporter les tickets de caisse (PDF)", Color.parseColor("#10B981"), Color.parseColor("#059669"), Color.parseColor("#064E3B"), Color.parseColor("#6EE7B7"));
        bReceipts.setTextSize(14);
        bReceipts.setOnClickListener(v -> {
            if (holder[0] != null) holder[0].dismiss();
            showExportReceiptsPeriodDialog();
        });
        LinearLayout.LayoutParams lp3 = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(52));
        box.addView(bReceipts, lp3);

        holder[0] = createStudioDialog("📤 Centre d'Exportation", box, null, null, null, null, tr("cancel"));
        holder[0].show();
    }

    private void showExportStocksOrExitsDialog(boolean isStocksExport) {
        ScrollView scroll = new ScrollView(this);
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(box);

        box.addView(createSectionLabel("🏢 Sélectionnez le(s) stock(s) :"));

        final List<CheckBox> stockBoxes = new ArrayList<>();
        for (String st : stocksList) {
            CheckBox cb = new CheckBox(this);
            cb.setText(st);
            cb.setTextColor(Color.WHITE);
            cb.setChecked(st.equals(currentStock));
            stockBoxes.add(cb);
            box.addView(cb);
        }

        box.addView(createSectionLabel("🏷️ Sélectionnez la ou les catégorie(s) :"));

        final List<CheckBox> catBoxes = new ArrayList<>();
        for (String cat : categoriesList) {
            CheckBox cb = new CheckBox(this);
            cb.setText(cat);
            cb.setTextColor(Color.WHITE);
            cb.setChecked(true);
            catBoxes.add(cb);
            box.addView(cb);
        }

        createStudioDialog(
                isStocksExport ? "📦 Exporter les stocks" : "🔴 Exporter les sorties",
                scroll,
                "📄 Générer PDF",
                () -> {
                    pendingExportStocks.clear();
                    for (CheckBox cb : stockBoxes) {
                        if (cb.isChecked()) pendingExportStocks.add(cb.getText().toString());
                    }
                    pendingExportCats.clear();
                    for (CheckBox cb : catBoxes) {
                        if (cb.isChecked()) pendingExportCats.add(cb.getText().toString());
                    }
                    if (pendingExportStocks.isEmpty() || pendingExportCats.isEmpty()) {
                        Toast.makeText(this, "Veuillez cocher au moins un stock et une catégorie.", Toast.LENGTH_SHORT).show();
                        return;
                    }
                    Intent intent = new Intent(Intent.ACTION_CREATE_DOCUMENT);
                    intent.addCategory(Intent.CATEGORY_OPENABLE);
                    intent.setType("application/pdf");
                    String prefix = isStocksExport ? "Stocks_" : "Sorties_";
                    intent.putExtra(Intent.EXTRA_TITLE, prefix + new SimpleDateFormat("yyyy-MM-dd_HHmm", Locale.getDefault()).format(new Date()) + ".pdf");
                    startActivityForResult(intent, isStocksExport ? REQ_EXPORT_STOCKS_PDF : REQ_EXPORT_EXITS_PDF);
                },
                null, null, tr("cancel")
        ).show();
    }

    private void showExportReceiptsPeriodDialog() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);

        box.addView(createSectionLabel("📅 Choisissez la période des tickets de caisse :"));

        RadioGroup rg = new RadioGroup(this);
        RadioButton rbDay = new RadioButton(this);
        rbDay.setId(101);
        rbDay.setText("Aujourd'hui (Tickets de la journée)");
        rbDay.setTextColor(Color.WHITE);
        rbDay.setChecked(true);
        rg.addView(rbDay);

        RadioButton rbWeek = new RadioButton(this);
        rbWeek.setId(102);
        rbWeek.setText("Cette semaine (7 derniers jours)");
        rbWeek.setTextColor(Color.WHITE);
        rg.addView(rbWeek);

        RadioButton rbMonth = new RadioButton(this);
        rbMonth.setId(103);
        rbMonth.setText("Ce mois-ci (30 derniers jours)");
        rbMonth.setTextColor(Color.WHITE);
        rg.addView(rbMonth);

        box.addView(rg);

        createStudioDialog(
                "🧾 Exporter les tickets",
                box,
                "📄 Générer PDF",
                () -> {
                    int checkedId = rg.getCheckedRadioButtonId();
                    pendingReceiptsPeriod = (checkedId == 102) ? 1 : ((checkedId == 103) ? 2 : 0);
                    Intent intent = new Intent(Intent.ACTION_CREATE_DOCUMENT);
                    intent.addCategory(Intent.CATEGORY_OPENABLE);
                    intent.setType("application/pdf");
                    String pName = pendingReceiptsPeriod == 0 ? "Jour_" : (pendingReceiptsPeriod == 1 ? "Semaine_" : "Mois_");
                    intent.putExtra(Intent.EXTRA_TITLE, "Tickets_" + pName + new SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(new Date()) + ".pdf");
                    startActivityForResult(intent, REQ_EXPORT_RECEIPTS_PERIOD_PDF);
                },
                null, null, tr("cancel")
        ).show();
    }

    private int drawCompanyPdfHeader(Canvas canvas, Paint paint, Paint linePaint, String docTitle, int pageWidth) {
        int y = 45;
        Bitmap userLogo = getUserCompanyLogoBitmap();
        String compName = (shopName != null && !shopName.trim().isEmpty()) ? shopName.trim() : "OptiStock";

        if (userLogo != null) {
            canvas.drawBitmap(Bitmap.createScaledBitmap(userLogo, 44, 44, true), 40, y - 10, null);
            paint.setTextSize(17f);
            paint.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
            paint.setColor(Color.rgb(15, 23, 42));
            canvas.drawText(compName, 94, y + 8, paint);
            paint.setTextSize(12f);
            paint.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.NORMAL));
            canvas.drawText(docTitle, 94, y + 25, paint);
            y += 44;
        } else {
            paint.setTextSize(18f);
            paint.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
            paint.setColor(Color.rgb(15, 23, 42));
            canvas.drawText(compName + " — " + docTitle, 40, y, paint);
            y += 22;
        }

        paint.setTextSize(9.5f);
        paint.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.NORMAL));
        paint.setColor(Color.rgb(71, 85, 105));
        String dateLine = "Date : " + new SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault()).format(new Date());
        if (senderEmail != null && !senderEmail.isEmpty()) dateLine += "  |  " + senderEmail;
        canvas.drawText(dateLine, 40, y, paint);
        y += 12;
        canvas.drawLine(40, y, pageWidth - 40, y, linePaint);
        return y + 18;
    }

    private void generateFilteredStocksPdfToUri(Uri uri) {
        try {
            PdfDocument pdf = new PdfDocument();
            Paint paint = new Paint();
            Paint linePaint = new Paint();
            linePaint.setColor(Color.LTGRAY);
            linePaint.setStrokeWidth(1f);

            int pageWidth = 595, pageHeight = 842, pageNumber = 1;
            PdfDocument.PageInfo pageInfo = new PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNumber).create();
            PdfDocument.Page page = pdf.startPage(pageInfo);
            Canvas canvas = page.getCanvas();

            int y = drawCompanyPdfHeader(canvas, paint, linePaint, "État des Stocks", pageWidth);

            paint.setColor(Color.BLACK);
            paint.setTextSize(10f);
            paint.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
            canvas.drawText("Photo", 40, y, paint);
            canvas.drawText("Produit", 82, y, paint);
            canvas.drawText("Stock", 250, y, paint);
            canvas.drawText("Catégorie", 350, y, paint);
            if (usePrices) canvas.drawText("Prix", 455, y, paint);
            canvas.drawText("Qté", 515, y, paint);
            y += 8; canvas.drawLine(40, y, 555, y, linePaint); y += 14;

            paint.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.NORMAL));
            double totalStockValue = 0.0;
            int totalUnits = 0;

            for (Product p : inventory) {
                if (!pendingExportStocks.contains(p.stockName)) continue;
                String pCat = p.category != null ? p.category : tr("uncategorized");
                if (!pendingExportCats.contains(pCat)) continue;

                if (y > 760) {
                    pdf.finishPage(page);
                    pageNumber++;
                    pageInfo = new PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNumber).create();
                    page = pdf.startPage(pageInfo);
                    canvas = page.getCanvas();
                    y = 50;
                }
                if (p.imagePath != null && !p.imagePath.isEmpty()) {
                    Bitmap b = loadBitmapFromInternalStorage(p.imagePath);
                    if (b != null) canvas.drawBitmap(Bitmap.createScaledBitmap(b, 28, 28, true), 40, y - 6, null);
                }
                canvas.drawText(p.name.length() > 26 ? p.name.substring(0, 24) + ".." : p.name, 82, y + 10, paint);
                canvas.drawText(p.stockName.length() > 14 ? p.stockName.substring(0, 12) + ".." : p.stockName, 250, y + 10, paint);
                canvas.drawText(pCat.length() > 14 ? pCat.substring(0, 12) + ".." : pCat, 350, y + 10, paint);
                if (usePrices) {
                    canvas.drawText(fmtMoney(p.price), 455, y + 10, paint);
                    totalStockValue += p.price * p.quantity;
                }
                totalUnits += p.quantity;
                paint.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
                canvas.drawText(String.valueOf(p.quantity), 515, y + 10, paint);
                paint.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.NORMAL));
                y += 32; canvas.drawLine(40, y - 6, 555, y - 6, linePaint);
            }

            y += 14;
            paint.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
            String summary = "Total unités : " + totalUnits;
            if (usePrices) summary += "   |   Valeur totale : " + fmtMoney(totalStockValue);
            canvas.drawText(summary, 40, y, paint);

            pdf.finishPage(page);
            OutputStream os = getContentResolver().openOutputStream(uri);
            if (os != null) { pdf.writeTo(os); os.close(); }
            pdf.close();
            Toast.makeText(this, tr("pdf_ok"), Toast.LENGTH_LONG).show();
        } catch (Exception e) {
            Toast.makeText(this, "Erreur PDF : " + e.getMessage(), Toast.LENGTH_LONG).show();
        }
    }

    private void generateFilteredExitsPdfToUri(Uri uri) {
        try {
            PdfDocument pdf = new PdfDocument();
            Paint paint = new Paint();
            Paint linePaint = new Paint();
            linePaint.setColor(Color.LTGRAY);
            linePaint.setStrokeWidth(1f);

            int pageWidth = 595, pageHeight = 842, pageNumber = 1;
            PdfDocument.PageInfo pageInfo = new PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNumber).create();
            PdfDocument.Page page = pdf.startPage(pageInfo);
            Canvas canvas = page.getCanvas();

            int y = drawCompanyPdfHeader(canvas, paint, linePaint, "Relevé des Sorties de Stock", pageWidth);

            paint.setColor(Color.BLACK);
            paint.setTextSize(10f);
            paint.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
            canvas.drawText("Date", 40, y, paint);
            canvas.drawText("Produit", 130, y, paint);
            canvas.drawText("Stock", 295, y, paint);
            canvas.drawText("Catégorie", 390, y, paint);
            canvas.drawText("Qté", 475, y, paint);
            canvas.drawText("Total", 515, y, paint);
            y += 8; canvas.drawLine(40, y, 555, y, linePaint); y += 14;

            paint.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.NORMAL));
            SimpleDateFormat sdf = new SimpleDateFormat("dd/MM/yy HH:mm", Locale.getDefault());
            int totalOutUnits = 0;
            double totalOutVal = 0.0;

            for (Movement m : movementsHistory) {
                if (!"OUT".equals(m.type)) continue;
                if (!pendingExportStocks.contains(m.stockName)) continue;
                String mCat = (m.category != null && !m.category.isEmpty()) ? m.category : findCategoryForBarcode(m.barcode);
                if (!pendingExportCats.contains(mCat)) continue;

                if (y > 760) {
                    pdf.finishPage(page);
                    pageNumber++;
                    pageInfo = new PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNumber).create();
                    page = pdf.startPage(pageInfo);
                    canvas = page.getCanvas();
                    y = 50;
                }
                canvas.drawText(sdf.format(new Date(m.timestamp)), 40, y, paint);
                String pName = m.productName != null ? m.productName : m.barcode;
                canvas.drawText(pName.length() > 24 ? pName.substring(0, 22) + ".." : pName, 130, y, paint);
                canvas.drawText(m.stockName.length() > 14 ? m.stockName.substring(0, 12) + ".." : m.stockName, 295, y, paint);
                canvas.drawText(mCat.length() > 14 ? mCat.substring(0, 12) + ".." : mCat, 390, y, paint);
                canvas.drawText("-" + m.quantity, 475, y, paint);
                double lineVal = m.quantity * m.unitPrice;
                canvas.drawText(fmtMoney(lineVal), 515, y, paint);

                totalOutUnits += m.quantity;
                totalOutVal += lineVal;
                y += 20; canvas.drawLine(40, y - 6, 555, y - 6, linePaint);
            }

            y += 14;
            paint.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
            canvas.drawText("Nombre d'articles : " + totalOutUnits + "   |   Montant total : " + fmtMoney(totalOutVal), 40, y, paint);

            pdf.finishPage(page);
            OutputStream os = getContentResolver().openOutputStream(uri);
            if (os != null) { pdf.writeTo(os); os.close(); }
            pdf.close();
            Toast.makeText(this, tr("pdf_ok"), Toast.LENGTH_LONG).show();
        } catch (Exception e) {
            Toast.makeText(this, "Erreur PDF Sorties : " + e.getMessage(), Toast.LENGTH_LONG).show();
        }
    }

    private void generateReceiptsPeriodPdfToUri(Uri uri) {
        try {
            long now = System.currentTimeMillis();
            long cutoffMs;
            String periodLabel;
            if (pendingReceiptsPeriod == 0) {
                Calendar cal = Calendar.getInstance();
                cal.set(Calendar.HOUR_OF_DAY, 0);
                cal.set(Calendar.MINUTE, 0);
                cal.set(Calendar.SECOND, 0);
                cutoffMs = cal.getTimeInMillis();
                periodLabel = "Tickets de la journée";
            } else if (pendingReceiptsPeriod == 1) {
                cutoffMs = now - (7L * 24L * 60L * 60L * 1000L);
                periodLabel = "Tickets de la semaine (7 derniers jours)";
            } else {
                cutoffMs = now - (30L * 24L * 60L * 60L * 1000L);
                periodLabel = "Tickets du mois (30 derniers jours)";
            }

            List<SavedReceipt> listToExport = new ArrayList<>();
            if (!currentReceipt.isEmpty()) {
                listToExport.add(createSavedReceiptObject(0.0, true));
            }
            for (SavedReceipt sr : savedReceiptsHistory) {
                if (sr.timestamp >= cutoffMs) listToExport.add(sr);
            }

            PdfDocument pdf = new PdfDocument();
            Paint paint = new Paint();
            Paint linePaint = new Paint();
            linePaint.setColor(Color.LTGRAY);
            linePaint.setStrokeWidth(1f);

            int pageWidth = 595, pageHeight = 842, pageNumber = 1, y = 50;
            PdfDocument.PageInfo pageInfo = new PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNumber).create();
            PdfDocument.Page page = pdf.startPage(pageInfo);
            Canvas canvas = page.getCanvas();

            String compName = (shopName != null && !shopName.trim().isEmpty()) ? shopName.trim().toUpperCase() : "OPTISTOCK";
            paint.setColor(Color.rgb(15, 23, 42));
            paint.setTextSize(22f);
            paint.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
            canvas.drawText(compName, 40, y, paint);
            y += 20;
            paint.setTextSize(12f);
            paint.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.NORMAL));
            canvas.drawText(periodLabel, 40, y, paint);
            y += 14;
            canvas.drawLine(40, y, pageWidth - 40, y, linePaint);
            y += 20;

            paint.setColor(Color.BLACK);
            SimpleDateFormat sdf = new SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault());
            double grandPeriodTotal = 0.0;

            if (listToExport.isEmpty()) {
                paint.setTextSize(12f);
                canvas.drawText("Aucun ticket de caisse enregistré sur cette période.", 40, y + 20, paint);
            } else {
                for (int idx = 0; idx < listToExport.size(); idx++) {
                    SavedReceipt sr = listToExport.get(idx);
                    if (y > 700) {
                        pdf.finishPage(page);
                        pageNumber++;
                        pageInfo = new PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNumber).create();
                        page = pdf.startPage(pageInfo);
                        canvas = page.getCanvas();
                        y = 50;
                    }
                    int countArt = 0;
                    for (ReceiptItem ri : sr.items) countArt += ri.quantity;

                    paint.setTextSize(11f);
                    paint.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
                    canvas.drawText("🧾 Ticket #" + (listToExport.size() - idx) + " — " + sdf.format(new Date(sr.timestamp)) + "  (Nombre d'articles : " + countArt + ")", 40, y, paint);
                    y += 16;

                    paint.setTextSize(10f);
                    paint.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.NORMAL));
                    for (ReceiptItem ri : sr.items) {
                        if (y > 770) {
                            pdf.finishPage(page);
                            pageNumber++;
                            pageInfo = new PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNumber).create();
                            page = pdf.startPage(pageInfo);
                            canvas = page.getCanvas();
                            y = 50;
                        }
                        canvas.drawText("• " + ri.name, 55, y, paint);
                        canvas.drawText(ri.quantity + " x " + fmtMoney(ri.unitPrice) + " = " + fmtMoney(ri.quantity * ri.unitPrice), 350, y, paint);
                        y += 15;
                    }
                    paint.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
                    canvas.drawText("Total Ticket : " + fmtMoney(sr.totalAmount), 350, y, paint);
                    grandPeriodTotal += sr.totalAmount;
                    y += 12;
                    canvas.drawLine(40, y, 555, y, linePaint);
                    y += 18;
                }

                y += 10;
                paint.setTextSize(13f);
                paint.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
                canvas.drawText("TOTAL DES TICKETS (" + listToExport.size() + ") : " + fmtMoney(grandPeriodTotal), 40, y, paint);
            }

            pdf.finishPage(page);
            OutputStream os = getContentResolver().openOutputStream(uri);
            if (os != null) { pdf.writeTo(os); os.close(); }
            pdf.close();
            Toast.makeText(this, tr("pdf_ok"), Toast.LENGTH_LONG).show();
        } catch (Exception e) {
            Toast.makeText(this, "Erreur PDF Tickets : " + e.getMessage(), Toast.LENGTH_LONG).show();
        }
    }

    private String findCategoryForBarcode(String barcode) {
        if (barcode != null) {
            for (Product p : inventory) {
                if (barcode.equalsIgnoreCase(p.barcode) && p.category != null) return p.category;
            }
        }
        return categoriesList.isEmpty() ? tr("uncategorized") : categoriesList.get(0);
    }

    private SavedReceipt createSavedReceiptObject(double discountVal, boolean isPercent) {
        SavedReceipt sr = new SavedReceipt();
        sr.timestamp = System.currentTimeMillis();
        sr.stockName = currentStock;
        double sub = 0.0;
        for (ReceiptItem item : currentReceipt) {
            ReceiptItem copy = new ReceiptItem();
            copy.barcode = item.barcode;
            copy.name = item.name;
            copy.quantity = item.quantity;
            copy.unitPrice = item.unitPrice;
            sr.items.add(copy);
            sub += item.quantity * item.unitPrice;
        }
        double disc = isPercent ? sub * (discountVal / 100.0) : discountVal;
        disc = Math.max(0.0, Math.min(sub, disc));
        sr.discountAmount = disc;
        sr.totalAmount = sub - disc;
        sr.receiptText = buildReceiptBodyText(discountVal, isPercent, true);
        return sr;
    }

    private void archiveCurrentReceiptIfNotEmpty(double discountVal, boolean isPercent) {
        if (currentReceipt.isEmpty()) return;
        SavedReceipt sr = createSavedReceiptObject(discountVal, isPercent);
        savedReceiptsHistory.add(0, sr);
        while (savedReceiptsHistory.size() > 300) {
            savedReceiptsHistory.remove(savedReceiptsHistory.size() - 1);
        }
    }

    private void updateStats() {
        int totalRefs = 0, totalUnits = 0, lowCount = 0;
        double totalStockVal = 0.0;
        for (Product p : inventory) {
            if (currentStock.equals(p.stockName)) {
                totalRefs++;
                totalUnits += p.quantity;
                totalStockVal += p.quantity * p.price;
                if (p.quantity <= lowStockThreshold) lowCount++;
            }
        }
        statsRefsValue.setText(String.valueOf(totalRefs));
        statsUnitsValue.setText(String.valueOf(totalUnits));
        statsLowValue.setText(String.valueOf(lowCount));

        if (usePrices) {
            stockValueBanner.setVisibility(View.VISIBLE);
            stockValueBanner.setText("💰 Valeur du stock (« " + currentStock + " ») : " + fmtMoney(totalStockVal));
        } else {
            stockValueBanner.setVisibility(View.GONE);
        }

        if (!isProUnlocked() && proBannerText != null) {
            proBannerText.setText(String.format(Locale.getDefault(), tr("free_banner_fmt"), inventory.size(), FREE_MAX_PRODUCTS));
        }

        emptyContainer.setVisibility(filteredInventory.isEmpty() ? View.VISIBLE : View.GONE);
        listView.setVisibility(filteredInventory.isEmpty() ? View.GONE : View.VISIBLE);

        int receiptCount = 0;
        double receiptSum = 0.0;
        for (ReceiptItem item : currentReceipt) {
            receiptCount += item.quantity;
            receiptSum += item.quantity * item.unitPrice;
        }
        sessionExitTotal = receiptSum;

        if (usePrices && (!currentReceipt.isEmpty() || sessionExitTotal > 0)) {
            exitTotalBanner.setVisibility(View.VISIBLE);
            exitTotalText.setText(String.format(Locale.getDefault(), tr("exit_banner"), receiptCount, fmtMoney(sessionExitTotal)));
        } else {
            exitTotalBanner.setVisibility(View.GONE);
        }
    }

    private void recordMovement(String type, String barcode, String productName, String category, int qty, String stockName, double unitPrice) {
        if (qty <= 0) return;
        Movement m = new Movement();
        m.timestamp = System.currentTimeMillis();
        m.type = type;
        m.barcode = barcode;
        m.productName = productName;
        m.category = category;
        m.quantity = qty;
        m.stockName = stockName;
        m.unitPrice = unitPrice;
        movementsHistory.add(0, m);
        while (movementsHistory.size() > 500) {
            movementsHistory.remove(movementsHistory.size() - 1);
        }
    }

    private void showHistoryDialog() {
        ScrollView scroll = new ScrollView(this);
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(box);

        if (movementsHistory.isEmpty()) {
            TextView emptyTv = new TextView(this);
            emptyTv.setText(tr("history_empty"));
            emptyTv.setTextColor(Color.parseColor("#94A3B8"));
            emptyTv.setGravity(Gravity.CENTER);
            emptyTv.setPadding(dp(16), dp(30), dp(16), dp(30));
            box.addView(emptyTv);
        } else {
            SimpleDateFormat sdf = new SimpleDateFormat("dd/MM HH:mm", Locale.getDefault());
            int limit = Math.min(movementsHistory.size(), 80);
            for (int i = 0; i < limit; i++) {
                Movement m = movementsHistory.get(i);
                boolean isIn = "IN".equals(m.type);
                LinearLayout row = new LinearLayout(this);
                row.setOrientation(LinearLayout.HORIZONTAL);
                row.setGravity(Gravity.CENTER_VERTICAL);
                row.setPadding(dp(12), dp(9), dp(12), dp(9));
                row.setBackground(createGradientBg(Color.parseColor("#1E293B"), Color.parseColor("#0F172A"), dp(12), dp(1), isIn ? Color.parseColor("#10B981") : Color.parseColor("#EF4444")));
                LinearLayout.LayoutParams rLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                rLp.setMargins(0, 0, 0, dp(6));

                LinearLayout left = new LinearLayout(this);
                left.setOrientation(LinearLayout.VERTICAL);
                TextView pTv = new TextView(this);
                pTv.setText((isIn ? "🟢 " : "🔴 ") + m.productName);
                pTv.setTextColor(Color.WHITE);
                pTv.setTextSize(13);
                pTv.setTypeface(null, Typeface.BOLD);

                String sub = sdf.format(new Date(m.timestamp)) + "  •  🏢 " + m.stockName;
                if (usePrices && m.unitPrice > 0) {
                    sub += "  •  " + fmtMoney(m.quantity * m.unitPrice);
                }
                TextView dTv = new TextView(this);
                dTv.setText(sub);
                dTv.setTextColor(Color.parseColor("#94A3B8"));
                dTv.setTextSize(11);

                left.addView(pTv);
                left.addView(dTv);
                row.addView(left, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

                TextView qTv = new TextView(this);
                qTv.setText((isIn ? "+" : "-") + m.quantity);
                qTv.setTextColor(isIn ? Color.parseColor("#34D399") : Color.parseColor("#F87171"));
                qTv.setTextSize(15);
                qTv.setTypeface(null, Typeface.BOLD);
                row.addView(qTv);

                box.addView(row, rLp);
            }
        }

        createStudioDialog(
                tr("history_title"),
                scroll,
                movementsHistory.isEmpty() ? null : tr("history_csv_btn"),
                this::startHistoryCsvExport,
                movementsHistory.isEmpty() ? null : tr("history_clear_btn"),
                () -> {
                    movementsHistory.clear();
                    saveData();
                },
                tr("cancel")
        ).show();
    }

    private void startHistoryCsvExport() {
        Intent intent = new Intent(Intent.ACTION_CREATE_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("text/csv");
        intent.putExtra(Intent.EXTRA_TITLE, "OptiStock_Historique_" + new SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(new Date()) + ".csv");
        startActivityForResult(intent, REQ_EXPORT_HISTORY_CSV);
    }

    private void generateHistoryCsvToUri(Uri uri) {
        try {
            StringBuilder sb = new StringBuilder();
            sb.append("\uFEFFDate;Type;Stock;Categorie;Code;Produit;Quantite;Prix_Unitaire;Total\n");
            SimpleDateFormat sdf = new SimpleDateFormat("dd/MM/yyyy HH:mm:ss", Locale.getDefault());
            for (Movement m : movementsHistory) {
                String typeStr = "IN".equals(m.type) ? "ENTREE" : "SORTIE";
                String cleanName = m.productName != null ? m.productName.replace(";", ",") : "";
                String cleanStock = m.stockName != null ? m.stockName.replace(";", ",") : "";
                String cleanCat = m.category != null ? m.category.replace(";", ",") : "";
                sb.append(String.format(Locale.getDefault(), "%s;%s;%s;%s;%s;%s;%d;%.2f;%.2f\n",
                        sdf.format(new Date(m.timestamp)), typeStr, cleanStock, cleanCat, m.barcode, cleanName, m.quantity, m.unitPrice, m.quantity * m.unitPrice));
            }
            OutputStream os = getContentResolver().openOutputStream(uri);
            if (os != null) {
                os.write(sb.toString().getBytes(StandardCharsets.UTF_8));
                os.close();
            }
            Toast.makeText(this, tr("csv_ok"), Toast.LENGTH_LONG).show();
        } catch (Exception e) {
            Toast.makeText(this, "Erreur CSV : " + e.getMessage(), Toast.LENGTH_LONG).show();
        }
    }

    // ==================== IMPORT CATALOGUE CSV / EXCEL ====================

    private void startCatalogCsvImport() {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("*/*");
        startActivityForResult(intent, REQ_IMPORT_CATALOG_CSV);
    }

    private void startSampleCsvExport() {
        Intent intent = new Intent(Intent.ACTION_CREATE_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("text/csv");
        intent.putExtra(Intent.EXTRA_TITLE, "Modele_Catalogue_OptiStock.csv");
        startActivityForResult(intent, REQ_EXPORT_SAMPLE_CSV);
    }

    private void generateSampleCsvToUri(Uri uri) {
        try {
            String sample = "\uFEFFCode;Nom;Quantite;Prix;Categorie;Stock\n"
                    + "3017620422003;Produit Exemple A;25;4.50;Général;" + currentStock + "\n"
                    + "REF-002;Article Exemple B;10;12.90;Matériel;" + currentStock + "\n";
            OutputStream os = getContentResolver().openOutputStream(uri);
            if (os != null) {
                os.write(sample.getBytes(StandardCharsets.UTF_8));
                os.close();
            }
            Toast.makeText(this, tr("csv_ok"), Toast.LENGTH_LONG).show();
        } catch (Exception e) {
            Toast.makeText(this, "Erreur modèle CSV : " + e.getMessage(), Toast.LENGTH_LONG).show();
        }
    }

    private void importCatalogFromCsvUri(Uri uri) {
        try {
            InputStream is = getContentResolver().openInputStream(uri);
            if (is == null) return;
            BufferedReader reader = new BufferedReader(new InputStreamReader(is, StandardCharsets.UTF_8));
            String line;
            int importedCount = 0;
            boolean firstLine = true;
            boolean hitLimit = false;

            while ((line = reader.readLine()) != null) {
                line = line.replace("\uFEFF", "").trim();
                if (line.isEmpty()) continue;

                String sep = line.contains(";") ? ";" : ",";
                String[] parts = line.split(sep, -1);

                if (firstLine) {
                    firstLine = false;
                    String low = line.toLowerCase();
                    if (low.contains("nom") || low.contains("name") || low.contains("produit") || low.contains("quantit")) {
                        continue;
                    }
                }

                String code = "", name = "", cat = currentStock, stock = currentStock;
                int qty = 1;
                double price = 0.0;

                if (parts.length == 1) {
                    name = parts[0].trim();
                } else {
                    code = parts[0].trim();
                    name = parts[1].trim();
                    if (parts.length >= 3) {
                        try { qty = Integer.parseInt(parts[2].trim()); } catch (Exception ignored) {}
                    }
                    if (parts.length >= 4) {
                        try { price = Double.parseDouble(parts[3].trim().replace(",", ".")); } catch (Exception ignored) {}
                    }
                    if (parts.length >= 5 && !parts[4].trim().isEmpty()) {
                        cat = parts[4].trim();
                    } else {
                        cat = categoriesList.isEmpty() ? tr("uncategorized") : categoriesList.get(0);
                    }
                    if (parts.length >= 6 && !parts[5].trim().isEmpty()) {
                        stock = parts[5].trim();
                    } else {
                        stock = currentStock;
                    }
                }

                if (name.isEmpty() && code.isEmpty()) continue;
                if (code.isEmpty()) code = "CSV-" + (System.currentTimeMillis() % 10000) + "-" + importedCount;
                if (name.isEmpty()) name = code;

                if (!isProUnlocked() && !stocksList.contains(stock) && stocksList.size() >= FREE_MAX_STOCKS) {
                    stock = currentStock;
                }
                if (!stocksList.contains(stock)) stocksList.add(stock);
                if (!categoriesList.contains(cat)) categoriesList.add(cat);

                Product existing = null;
                for (Product p : inventory) {
                    if (p.barcode.equalsIgnoreCase(code) && stock.equals(p.stockName)) {
                        existing = p;
                        break;
                    }
                }

                if (existing != null) {
                    existing.name = name;
                    existing.quantity += Math.max(0, qty);
                    if (price > 0) existing.price = price;
                    existing.category = cat;
                    importedCount++;
                } else {
                    if (!isProUnlocked() && inventory.size() >= FREE_MAX_PRODUCTS) {
                        hitLimit = true;
                        break;
                    }
                    Product np = new Product();
                    np.barcode = code;
                    np.name = name;
                    np.quantity = Math.max(0, qty);
                    np.price = Math.max(0.0, price);
                    np.category = cat;
                    np.stockName = stock;
                    np.imagePath = "";
                    inventory.add(0, np);
                    importedCount++;
                }
            }
            reader.close();
            saveData();
            applyThemeAndLang();
            Toast.makeText(this, "✅ " + importedCount + " produit(s) importé(s) !", Toast.LENGTH_LONG).show();
            if (hitLimit) {
                showUpgradeProDialog(tr("limit_prod_msg"));
            }
        } catch (Exception e) {
            Toast.makeText(this, "Erreur import CSV : " + e.getMessage(), Toast.LENGTH_LONG).show();
        }
    }

    // ==================== TICKET DE CAISSE ====================

    private String buildReceiptBodyText(double discountVal, boolean isPercent, boolean includeHeaderTitle) {
        StringBuilder sb = new StringBuilder();
        String title = (shopName != null && !shopName.trim().isEmpty()) ? shopName.trim().toUpperCase() : "OPTISTOCK";

        if (includeHeaderTitle) {
            sb.append("================================\n");
            sb.append("      ").append(title).append("\n");
        }
        sb.append("--------------------------------\n");
        if (senderEmail != null && !senderEmail.isEmpty()) {
            sb.append("  ").append(senderEmail).append("\n");
        }
        sb.append("  Date : ").append(new SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault()).format(new Date())).append("\n");
        sb.append("--------------------------------\n\n");

        double subtotal = 0.0;
        int totalQty = 0;
        for (ReceiptItem item : currentReceipt) {
            double lineTotal = item.quantity * item.unitPrice;
            subtotal += lineTotal;
            totalQty += item.quantity;
            String pName = item.name != null ? item.name : item.barcode;
            if (pName.length() > 22) pName = pName.substring(0, 20) + "..";
            sb.append("• ").append(pName).append("\n");
            sb.append("  ").append(item.quantity).append(" x ").append(fmtMoney(item.unitPrice)).append("  =  ").append(fmtMoney(lineTotal)).append("\n");
        }

        double discountAmt = isPercent ? subtotal * (discountVal / 100.0) : discountVal;
        discountAmt = Math.max(0.0, Math.min(subtotal, discountAmt));
        double finalTotal = subtotal - discountAmt;

        sb.append("\n--------------------------------\n");
        sb.append("NOMBRE D'ARTICLES : ").append(totalQty).append("\n");
        if (discountAmt > 0.001) {
            sb.append("SOUS-TOTAL        : ").append(fmtMoney(subtotal)).append("\n");
            String discTag = isPercent ? String.format(Locale.getDefault(), "REMISE (%.0f%%)     ", discountVal) : "REMISE            ";
            sb.append(discTag).append(": -").append(fmtMoney(discountAmt)).append("\n");
        }
        sb.append("TOTAL À PAYER     : ").append(fmtMoney(finalTotal)).append("\n");
        sb.append("================================\n");
        sb.append("   Merci de votre confiance !\n");
        return sb.toString();
    }

    private void showReceiptDialog() {
        ScrollView scroll = new ScrollView(this);
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(box);

        final double[] discVal = {0.0};
        final boolean[] discIsPct = {true};

        LinearLayout discRow = new LinearLayout(this);
        discRow.setOrientation(LinearLayout.HORIZONTAL);
        discRow.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams discRowLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        discRowLp.setMargins(0, 0, 0, dp(8));

        TextView discTv = new TextView(this);
        discTv.setText(tr("discount_label"));
        discTv.setTextColor(Color.WHITE);
        discTv.setTypeface(null, Typeface.BOLD);
        discTv.setTextSize(13);
        discRow.addView(discTv);

        EditText discInput = createStyledInput("0", "");
        discInput.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        discInput.setGravity(Gravity.CENTER);
        discInput.setSingleLine(true);
        LinearLayout.LayoutParams dInLp = new LinearLayout.LayoutParams(dp(72), dp(40));
        dInLp.setMargins(dp(8), 0, dp(6), 0);
        discRow.addView(discInput, dInLp);

        Button btnToggleUnit = createStudioButton("%", Color.parseColor("#0EA5E9"), Color.parseColor("#0284C7"), Color.parseColor("#075985"), Color.parseColor("#7DD3FC"));
        btnToggleUnit.setPadding(0, 0, 0, dp(4));
        discRow.addView(btnToggleUnit, new LinearLayout.LayoutParams(dp(44), dp(40)));

        Button btnReceiptPdf = createStudioButton(tr("receipt_pdf_btn"), Color.parseColor("#10B981"), Color.parseColor("#059669"), Color.parseColor("#064E3B"), Color.parseColor("#6EE7B7"));
        btnReceiptPdf.setTextSize(12);
        LinearLayout.LayoutParams rPdfLp = new LinearLayout.LayoutParams(0, dp(40), 1f);
        rPdfLp.setMargins(dp(8), 0, 0, 0);
        discRow.addView(btnReceiptPdf, rPdfLp);

        box.addView(discRow, discRowLp);

        LinearLayout paperTicketCard = new LinearLayout(this);
        paperTicketCard.setOrientation(LinearLayout.VERTICAL);
        paperTicketCard.setGravity(Gravity.CENTER_HORIZONTAL);
        paperTicketCard.setBackground(createRoundedBg(Color.parseColor("#F8FAFC"), dp(12), dp(1.5f), Color.parseColor("#94A3B8")));
        paperTicketCard.setPadding(dp(14), dp(14), dp(14), dp(12));

        TextView bigCompanyTitle = new TextView(this);
        String compTitle = (shopName != null && !shopName.trim().isEmpty()) ? shopName.trim().toUpperCase() : "OPTISTOCK";
        bigCompanyTitle.setText(compTitle);
        bigCompanyTitle.setTextSize(22);
        bigCompanyTitle.setTypeface(null, Typeface.BOLD);
        bigCompanyTitle.setTextColor(Color.parseColor("#0F172A"));
        bigCompanyTitle.setGravity(Gravity.CENTER);
        bigCompanyTitle.setPadding(0, 0, 0, dp(4));
        paperTicketCard.addView(bigCompanyTitle);

        TextView ticketView = new TextView(this);
        ticketView.setText(buildReceiptBodyText(0.0, true, false));
        ticketView.setTypeface(Typeface.MONOSPACE);
        ticketView.setTextSize(12);
        ticketView.setTextColor(Color.parseColor("#0F172A"));
        paperTicketCard.addView(ticketView, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        box.addView(paperTicketCard);

        Runnable refreshTicketPreview = () -> {
            double v = 0.0;
            try { v = Double.parseDouble(discInput.getText().toString().trim().replace(",", ".")); } catch (Exception ignored) {}
            discVal[0] = Math.max(0.0, v);
            ticketView.setText(buildReceiptBodyText(discVal[0], discIsPct[0], false));
        };

        btnToggleUnit.setOnClickListener(v -> {
            discIsPct[0] = !discIsPct[0];
            btnToggleUnit.setText(discIsPct[0] ? "%" : currencySymbol);
            refreshTicketPreview.run();
        });

        discInput.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) { refreshTicketPreview.run(); }
            @Override public void afterTextChanged(Editable s) {}
        });

        btnReceiptPdf.setOnClickListener(v -> {
            pendingReceiptDiscountVal = discVal[0];
            pendingReceiptDiscountPct = discIsPct[0];
            archiveCurrentReceiptIfNotEmpty(discVal[0], discIsPct[0]);
            saveData();
            startSingleReceiptPdfExport();
        });

        TextView senderInfoTv = new TextView(this);
        String senderStatus = senderEmail.isEmpty()
                ? "💡 Envoi via l'application Mail du téléphone (ou configurez l'envoi direct dans ⚙️ Options)"
                : "📤 Expéditeur lié : " + senderEmail + (!senderAppPass.isEmpty() ? " (Envoi direct SMTP actif)" : " (Via application Mail)");
        senderInfoTv.setText(senderStatus);
        senderInfoTv.setTextSize(11);
        senderInfoTv.setTextColor(Color.parseColor("#38BDF8"));
        senderInfoTv.setPadding(0, dp(10), 0, dp(6));
        box.addView(senderInfoTv);

        EditText emailInput = createStyledInput(tr("client_search_hint"), "");
        emailInput.setInputType(InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS);
        emailInput.setSingleLine(true);
        box.addView(emailInput);

        TextView savedLabel = createSectionLabel(tr("saved_clients_label"));
        box.addView(savedLabel);

        LinearLayout clientsListContainer = new LinearLayout(this);
        clientsListContainer.setOrientation(LinearLayout.VERTICAL);
        box.addView(clientsListContainer);

        Runnable refreshClientSuggestions = new Runnable() {
            @Override
            public void run() {
                clientsListContainer.removeAllViews();
                String q = emailInput.getText().toString().trim().toLowerCase();
                int shown = 0;
                for (int i = 0; i < clientEmails.size(); i++) {
                    final String savedMail = clientEmails.get(i);
                    if (q.isEmpty() || savedMail.toLowerCase().contains(q)) {
                        LinearLayout row = new LinearLayout(MainActivity.this);
                        row.setOrientation(LinearLayout.HORIZONTAL);
                        row.setGravity(Gravity.CENTER_VERTICAL);
                        LinearLayout.LayoutParams rowLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                        rowLp.setMargins(0, dp(2), 0, dp(2));

                        Button selectBtn = createStudioButton("👤 " + savedMail, Color.parseColor("#2563EB"), Color.parseColor("#1D4ED8"), Color.parseColor("#1E3A8A"), Color.parseColor("#93C5FD"));
                        selectBtn.setTextSize(12);
                        selectBtn.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
                        selectBtn.setOnClickListener(v -> {
                            emailInput.setText(savedMail);
                            emailInput.setSelection(savedMail.length());
                        });
                        row.addView(selectBtn, new LinearLayout.LayoutParams(0, dp(38), 1f));

                        Button delBtn = createStudioButton("🗑️", Color.parseColor("#EF4444"), Color.parseColor("#B91C1C"), Color.parseColor("#7F1D1D"), Color.parseColor("#FCA5A5"));
                        delBtn.setTextSize(11);
                        delBtn.setPadding(0, 0, 0, dp(4));
                        delBtn.setOnClickListener(v -> {
                            clientEmails.remove(savedMail);
                            saveData();
                            this.run();
                        });
                        LinearLayout.LayoutParams dLp = new LinearLayout.LayoutParams(dp(42), dp(38));
                        dLp.setMargins(dp(4), 0, 0, 0);
                        row.addView(delBtn, dLp);

                        clientsListContainer.addView(row, rowLp);
                        shown++;
                        if (shown >= 5) break;
                    }
                }
                savedLabel.setVisibility(shown > 0 ? View.VISIBLE : View.GONE);
            }
        };

        emailInput.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) { refreshClientSuggestions.run(); }
            @Override public void afterTextChanged(Editable s) {}
        });
        refreshClientSuggestions.run();

        createStudioDialog(
                tr("receipt_title"),
                scroll,
                tr("send_email_btn"),
                () -> {
                    String targetEmail = emailInput.getText().toString().trim();
                    if (targetEmail.isEmpty() || !targetEmail.contains("@")) {
                        Toast.makeText(MainActivity.this, tr("email_invalid"), Toast.LENGTH_SHORT).show();
                        return;
                    }
                    if (!clientEmails.contains(targetEmail)) {
                        clientEmails.add(0, targetEmail);
                    }
                    archiveCurrentReceiptIfNotEmpty(discVal[0], discIsPct[0]);
                    saveData();
                    String subject = "Ticket de caisse - " + (shopName.isEmpty() ? "OptiStock" : shopName);
                    String body = buildReceiptBodyText(discVal[0], discIsPct[0], true);
                    dispatchReceiptEmail(targetEmail, subject, body);
                },
                tr("clear_receipt_btn"),
                () -> {
                    archiveCurrentReceiptIfNotEmpty(discVal[0], discIsPct[0]);
                    currentReceipt.clear();
                    lastExitTotal = 0.0;
                    sessionExitTotal = 0.0;
                    saveData();
                    updateStats();
                },
                tr("cancel")
        ).show();
    }

    private void startSingleReceiptPdfExport() {
        Intent intent = new Intent(Intent.ACTION_CREATE_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("application/pdf");
        intent.putExtra(Intent.EXTRA_TITLE, "Ticket_" + new SimpleDateFormat("yyyy-MM-dd_HHmm", Locale.getDefault()).format(new Date()) + ".pdf");
        startActivityForResult(intent, REQ_CREATE_SINGLE_RECEIPT_PDF);
    }

    private void generateSingleReceiptPdfToUri(Uri uri, double discountVal, boolean isPercent) {
        try {
            PdfDocument pdf = new PdfDocument();
            Paint paint = new Paint();
            Paint linePaint = new Paint();
            linePaint.setColor(Color.LTGRAY);
            linePaint.setStrokeWidth(1f);

            int pageWidth = 420, pageHeight = 680, pageNumber = 1, y = 50;
            PdfDocument.PageInfo pageInfo = new PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNumber).create();
            PdfDocument.Page page = pdf.startPage(pageInfo);
            Canvas canvas = page.getCanvas();

            String title = (shopName != null && !shopName.trim().isEmpty()) ? shopName.trim().toUpperCase() : "OPTISTOCK";
            paint.setTextSize(24f);
            paint.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
            paint.setColor(Color.rgb(15, 23, 42));
            paint.setTextAlign(Paint.Align.CENTER);
            canvas.drawText(title, pageWidth / 2f, y, paint);
            paint.setTextAlign(Paint.Align.LEFT);
            y += 22;

            paint.setTextSize(10f);
            paint.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.NORMAL));
            if (!senderEmail.isEmpty()) {
                canvas.drawText(senderEmail, 30, y, paint);
                y += 14;
            }
            canvas.drawText("Ticket de caisse • " + new SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault()).format(new Date()), 30, y, paint);
            y += 16;
            canvas.drawLine(30, y, 390, y, linePaint);
            y += 16;

            paint.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
            canvas.drawText("Article", 30, y, paint);
            canvas.drawText("Qté", 230, y, paint);
            canvas.drawText("P.U.", 275, y, paint);
            canvas.drawText("Total", 340, y, paint);
            y += 8; canvas.drawLine(30, y, 390, y, linePaint); y += 16;

            paint.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.NORMAL));
            double subtotal = 0.0;
            int totalArticles = 0;
            for (ReceiptItem item : currentReceipt) {
                if (y > 600) {
                    pdf.finishPage(page);
                    pageNumber++;
                    pageInfo = new PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNumber).create();
                    page = pdf.startPage(pageInfo);
                    canvas = page.getCanvas();
                    y = 45;
                }
                double lineTotal = item.quantity * item.unitPrice;
                subtotal += lineTotal;
                totalArticles += item.quantity;
                String pName = item.name != null ? item.name : item.barcode;
                canvas.drawText(pName.length() > 26 ? pName.substring(0, 24) + ".." : pName, 30, y, paint);
                canvas.drawText(String.valueOf(item.quantity), 235, y, paint);
                canvas.drawText(fmtMoney(item.unitPrice), 270, y, paint);
                canvas.drawText(fmtMoney(lineTotal), 335, y, paint);
                y += 20;
            }

            double discountAmt = isPercent ? subtotal * (discountVal / 100.0) : discountVal;
            discountAmt = Math.max(0.0, Math.min(subtotal, discountAmt));
            double finalTotal = subtotal - discountAmt;

            y += 6; canvas.drawLine(30, y, 390, y, linePaint); y += 18;
            paint.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
            canvas.drawText("Nombre d'articles : " + totalArticles, 30, y, paint);
            y += 18;

            paint.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.NORMAL));
            if (discountAmt > 0.001) {
                canvas.drawText("Sous-total : " + fmtMoney(subtotal), 230, y, paint);
                y += 16;
                canvas.drawText("Remise : -" + fmtMoney(discountAmt), 230, y, paint);
                y += 18;
            }
            paint.setTextSize(13f); paint.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
            canvas.drawText("TOTAL À PAYER : " + fmtMoney(finalTotal), 195, y, paint);

            y += 28;
            paint.setTextSize(9f); paint.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.NORMAL));
            canvas.drawText("Merci de votre confiance !", 30, y, paint);

            pdf.finishPage(page);
            OutputStream os = getContentResolver().openOutputStream(uri);
            if (os != null) { pdf.writeTo(os); os.close(); }
            pdf.close();
            Toast.makeText(this, tr("pdf_ok"), Toast.LENGTH_LONG).show();
        } catch (Exception e) {
            Toast.makeText(this, "Erreur Ticket PDF : " + e.getMessage(), Toast.LENGTH_LONG).show();
        }
    }

    private void dispatchReceiptEmail(String toEmail, String subject, String bodyText) {
        if (!senderEmail.isEmpty() && !senderAppPass.isEmpty()) {
            AlertDialog progress = new AlertDialog.Builder(this)
                    .setMessage("📤 Envoi automatique du ticket à " + toEmail + "...")
                    .setCancelable(false)
                    .create();
            progress.show();

            executor.execute(() -> {
                boolean ok = sendSmtpEmail(smtpHost, smtpPort, senderEmail.trim(), senderAppPass.trim(), toEmail, subject, bodyText);
                mainHandler.post(() -> {
                    progress.dismiss();
                    if (ok) {
                        Toast.makeText(MainActivity.this, tr("email_sent_ok"), Toast.LENGTH_LONG).show();
                    } else {
                        launchEmailClientFallback(toEmail, subject, bodyText);
                    }
                });
            });
        } else {
            launchEmailClientFallback(toEmail, subject, bodyText);
        }
    }

    private void launchEmailClientFallback(String toEmail, String subject, String bodyText) {
        try {
            Intent intent = new Intent(Intent.ACTION_SENDTO);
            intent.setData(Uri.parse("mailto:"));
            intent.putExtra(Intent.EXTRA_EMAIL, new String[]{toEmail});
            intent.putExtra(Intent.EXTRA_SUBJECT, subject);
            intent.putExtra(Intent.EXTRA_TEXT, bodyText);
            startActivity(Intent.createChooser(intent, "Envoyer le ticket"));
        } catch (Exception e) {
            Toast.makeText(this, "Erreur ouverture mail : " + e.getMessage(), Toast.LENGTH_LONG).show();
        }
    }

    private boolean sendSmtpEmail(String host, String portStr, String fromUser, String appPass, String toMail, String subject, String body) {
        try {
            int port = 587;
            try { port = Integer.parseInt(portStr.trim()); } catch (Exception ignored) {}

            Socket socket;
            BufferedReader reader;
            PrintWriter writer;

            if (port == 465) {
                SSLSocketFactory sslFactory = (SSLSocketFactory) SSLSocketFactory.getDefault();
                socket = sslFactory.createSocket(host, port);
                socket.setSoTimeout(10000);
                reader = new BufferedReader(new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8));
                writer = new PrintWriter(new OutputStreamWriter(socket.getOutputStream(), StandardCharsets.UTF_8), true);
                reader.readLine();
                writer.println("EHLO optistock");
                String line;
                while ((line = reader.readLine()) != null) {
                    if (line.startsWith("250 ")) break;
                }
            } else {
                socket = new Socket();
                socket.connect(new InetSocketAddress(host, port), 10000);
                socket.setSoTimeout(10000);
                reader = new BufferedReader(new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8));
                writer = new PrintWriter(new OutputStreamWriter(socket.getOutputStream(), StandardCharsets.UTF_8), true);
                reader.readLine();
                writer.println("EHLO optistock");
                String line;
                while ((line = reader.readLine()) != null) {
                    if (line.startsWith("250 ")) break;
                }
                writer.println("STARTTLS");
                String tlsResp = reader.readLine();
                if (tlsResp == null || !tlsResp.startsWith("220")) {
                    socket.close();
                    return false;
                }
                SSLSocketFactory sslFactory = (SSLSocketFactory) SSLSocketFactory.getDefault();
                SSLSocket sslSocket = (SSLSocket) sslFactory.createSocket(socket, host, port, true);
                sslSocket.setSoTimeout(10000);
                sslSocket.startHandshake();
                socket = sslSocket;
                reader = new BufferedReader(new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8));
                writer = new PrintWriter(new OutputStreamWriter(socket.getOutputStream(), StandardCharsets.UTF_8), true);
                writer.println("EHLO optistock");
                while ((line = reader.readLine()) != null) {
                    if (line.startsWith("250 ")) break;
                }
            }

            writer.println("AUTH LOGIN");
            reader.readLine();
            writer.println(Base64.encodeToString(fromUser.getBytes(StandardCharsets.UTF_8), Base64.NO_WRAP));
            reader.readLine();
            writer.println(Base64.encodeToString(appPass.replace(" ", "").getBytes(StandardCharsets.UTF_8), Base64.NO_WRAP));
            String authResp = reader.readLine();
            if (authResp == null || !authResp.startsWith("235")) {
                socket.close();
                return false;
            }

            writer.println("MAIL FROM:<" + fromUser + ">");
            reader.readLine();
            writer.println("RCPT TO:<" + toMail + ">");
            reader.readLine();
            writer.println("DATA");
            reader.readLine();

            writer.println("From: " + (shopName.isEmpty() ? "OptiStock" : shopName) + " <" + fromUser + ">");
            writer.println("To: <" + toMail + ">");
            writer.println("Subject: " + subject);
            writer.println("Content-Type: text/plain; charset=UTF-8");
            writer.println();
            writer.println(body);
            writer.println(".");
            reader.readLine();
            writer.println("QUIT");
            socket.close();
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    // ==================== CRÉATION DE STOCK, CATÉGORIES & OPTIONS ====================

    private void showCreateStockDialog() {
        EditText input = createStyledInput(tr("new_stock_hint"), "");
        createStudioDialog(
                tr("new_stock_title"),
                input,
                tr("save"),
                () -> {
                    String name = input.getText().toString().trim();
                    if (!name.isEmpty()) {
                        if (!stocksList.contains(name)) stocksList.add(name);
                        currentStock = name;
                        saveData();
                        applyThemeAndLang();
                    }
                },
                null, null, tr("cancel")
        ).show();
    }

    private void deleteCurrentStock() {
        if (stocksList.size() <= 1) return;
        for (int i = inventory.size() - 1; i >= 0; i--) {
            if (currentStock.equals(inventory.get(i).stockName)) {
                inventory.remove(i);
            }
        }
        stocksList.remove(currentStock);
        currentStock = stocksList.get(0);
        saveData();
        applyThemeAndLang();
    }

    private void showCreateCategoryDialog() {
        EditText input = createStyledInput(tr("new_cat_hint"), "");
        createStudioDialog(
                "➕ " + tr("category_label"),
                input,
                tr("save"),
                () -> {
                    String cat = input.getText().toString().trim();
                    if (!cat.isEmpty() && !categoriesList.contains(cat)) {
                        categoriesList.add(cat);
                        selectedCategoryFilter = cat;
                        saveData();
                        applyThemeAndLang();
                    }
                },
                null, null, tr("cancel")
        ).show();
    }

    private void showOptionsDialog() {
        ScrollView scroll = new ScrollView(this);
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(box);

        box.addView(createSectionLabel(tr("opt_lang")));

        Spinner langSpinner = new Spinner(this);
        List<String> langLabels = new ArrayList<>();
        langLabels.add(tr("lang_sys"));
        langLabels.add("🇫🇷 Français");
        langLabels.add("🇬🇧 English");
        langLabels.add("🇪🇸 Español");
        String[] langCodes = {"SYS", "FR", "EN", "ES"};
        langSpinner.setAdapter(createStyledSpinnerAdapter(langLabels));
        langSpinner.setBackground(createRoundedBg(Color.parseColor("#091326"), dp(12), dp(1.5f), Color.parseColor("#2563EB")));
        int curIdx = 0;
        for (int i = 0; i < langCodes.length; i++) if (langCodes[i].equals(langPref)) curIdx = i;
        langSpinner.setSelection(curIdx);
        box.addView(langSpinner);

        // Sélecteur de devise
        box.addView(createSectionLabel(tr("opt_currency")));
        Spinner currSpinner = new Spinner(this);
        List<String> currLabels = new ArrayList<>();
        currLabels.add("€ (Euro)");
        currLabels.add("$ (Dollar)");
        currLabels.add("CHF (Franc Suisse)");
        currLabels.add("£ (Livre Sterling)");
        String[] currCodes = {"€", "$", "CHF", "£"};
        currSpinner.setAdapter(createStyledSpinnerAdapter(currLabels));
        currSpinner.setBackground(createRoundedBg(Color.parseColor("#091326"), dp(12), dp(1.5f), Color.parseColor("#2563EB")));
        int curCurrIdx = 0;
        for (int i = 0; i < currCodes.length; i++) if (currCodes[i].equals(currencySymbol)) curCurrIdx = i;
        currSpinner.setSelection(curCurrIdx);
        box.addView(currSpinner);

        Switch darkSwitch = new Switch(this);
        darkSwitch.setText(tr("opt_dark"));
        darkSwitch.setTextColor(Color.WHITE);
        darkSwitch.setChecked(isDarkMode);
        darkSwitch.setPadding(0, dp(12), 0, dp(6));
        box.addView(darkSwitch);

        Switch scannerSwitch = new Switch(this);
        scannerSwitch.setText(tr("opt_scanner"));
        scannerSwitch.setTextColor(Color.WHITE);
        scannerSwitch.setChecked(useScanner);
        scannerSwitch.setPadding(0, dp(6), 0, dp(6));
        box.addView(scannerSwitch);

        Switch priceSwitch = new Switch(this);
        priceSwitch.setText(tr("opt_prices"));
        priceSwitch.setTextColor(Color.WHITE);
        priceSwitch.setChecked(usePrices);
        priceSwitch.setPadding(0, dp(6), 0, dp(8));
        box.addView(priceSwitch);

        box.addView(createSectionLabel(tr("opt_low_thresh")));
        EditText threshInput = createStyledInput("3", String.valueOf(lowStockThreshold));
        threshInput.setInputType(InputType.TYPE_CLASS_NUMBER);
        threshInput.setSingleLine(true);
        box.addView(threshInput);

        box.addView(createSectionLabel(tr("opt_shop_name")));
        EditText shopInput = createStyledInput("Ex: Mon Entreprise", shopName);
        shopInput.setSingleLine(true);
        box.addView(shopInput);

        box.addView(createSectionLabel(tr("opt_custom_logo")));

        LinearLayout logoPickRow = new LinearLayout(this);
        logoPickRow.setOrientation(LinearLayout.HORIZONTAL);
        logoPickRow.setGravity(Gravity.CENTER_VERTICAL);

        tempCustomLogoPath = customLogoPath;
        optionsLogoPreview = new ImageView(this);
        optionsLogoPreview.setScaleType(ImageView.ScaleType.CENTER_CROP);
        optionsLogoPreview.setBackground(createRoundedBg(Color.parseColor("#091326"), dp(10), dp(1.5f), Color.parseColor("#38BDF8")));
        if (!tempCustomLogoPath.isEmpty()) {
            Bitmap b = loadBitmapFromInternalStorage(tempCustomLogoPath);
            if (b != null) optionsLogoPreview.setImageBitmap(b);
            else optionsLogoPreview.setImageResource(android.R.drawable.ic_menu_gallery);
        } else {
            optionsLogoPreview.setImageResource(android.R.drawable.ic_menu_gallery);
        }
        LinearLayout.LayoutParams oImgLp = new LinearLayout.LayoutParams(dp(56), dp(56));
        oImgLp.setMargins(0, 0, dp(12), 0);
        logoPickRow.addView(optionsLogoPreview, oImgLp);

        Button btnPickLogo = createStudioButton(tr("pick_logo_btn"), Color.parseColor("#0EA5E9"), Color.parseColor("#0284C7"), Color.parseColor("#075985"), Color.parseColor("#7DD3FC"));
        btnPickLogo.setOnClickListener(v -> {
            Intent intent = new Intent(Intent.ACTION_PICK, MediaStore.Images.Media.EXTERNAL_CONTENT_URI);
            startActivityForResult(intent, REQ_PICK_CUSTOM_LOGO);
        });
        logoPickRow.addView(btnPickLogo, new LinearLayout.LayoutParams(0, dp(44), 1f));
        box.addView(logoPickRow);

        box.addView(createSectionLabel(tr("csv_import_section")));

        Button btnImportCsv = createStudioButton(tr("csv_import_btn"), Color.parseColor("#10B981"), Color.parseColor("#059669"), Color.parseColor("#064E3B"), Color.parseColor("#6EE7B7"));
        btnImportCsv.setOnClickListener(v -> startCatalogCsvImport());
        LinearLayout.LayoutParams impCsvLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(44));
        impCsvLp.setMargins(0, 0, 0, dp(6));
        box.addView(btnImportCsv, impCsvLp);

        Button btnSampleCsv = createStudioButton(tr("csv_sample_btn"), Color.parseColor("#3B82F6"), Color.parseColor("#1D4ED8"), Color.parseColor("#1E3A8A"), Color.parseColor("#93C5FD"));
        btnSampleCsv.setOnClickListener(v -> startSampleCsvExport());
        LinearLayout.LayoutParams smpCsvLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(44));
        box.addView(btnSampleCsv, smpCsvLp);

        box.addView(createSectionLabel("📤 Configuration d'envoi E-mail direct (SMTP) *"));

        TextView smtpHelpTv = new TextView(this);
        smtpHelpTv.setText(tr("smtp_help_note"));
        smtpHelpTv.setTextColor(Color.parseColor("#E2E8F0"));
        smtpHelpTv.setTextSize(11.5f);
        smtpHelpTv.setLineSpacing(dp(2), 1f);
        smtpHelpTv.setPadding(dp(12), dp(10), dp(12), dp(10));
        smtpHelpTv.setBackground(createRoundedBg(Color.parseColor("#112240"), dp(12), dp(1.5f), Color.parseColor("#F59E0B")));
        LinearLayout.LayoutParams helpLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        helpLp.setMargins(0, 0, 0, dp(8));
        box.addView(smtpHelpTv, helpLp);

        EditText hostInput = createStyledInput(tr("opt_smtp_host"), smtpHost);
        hostInput.setSingleLine(true);
        LinearLayout.LayoutParams inLp1 = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        inLp1.setMargins(0, 0, 0, dp(6));
        box.addView(hostInput, inLp1);

        EditText portInput = createStyledInput(tr("opt_smtp_port"), smtpPort);
        portInput.setInputType(InputType.TYPE_CLASS_NUMBER);
        portInput.setSingleLine(true);
        LinearLayout.LayoutParams inLp2 = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        inLp2.setMargins(0, 0, 0, dp(6));
        box.addView(portInput, inLp2);

        EditText senderInput = createStyledInput(tr("opt_sender_email"), senderEmail);
        senderInput.setInputType(InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS);
        senderInput.setSingleLine(true);
        LinearLayout.LayoutParams inLp3 = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        inLp3.setMargins(0, 0, 0, dp(6));
        box.addView(senderInput, inLp3);

        EditText passInput = createStyledInput(tr("opt_sender_pass"), senderAppPass);
        passInput.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        passInput.setSingleLine(true);
        box.addView(passInput);

        box.addView(createSectionLabel(tr("backup_section")));

        Button btnExportBackup = createStudioButton(tr("backup_export_btn"), Color.parseColor("#6366F1"), Color.parseColor("#4F46E5"), Color.parseColor("#312E81"), Color.parseColor("#A5B4FC"));
        btnExportBackup.setOnClickListener(v -> startBackupExport());
        LinearLayout.LayoutParams bkpLp1 = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(44));
        bkpLp1.setMargins(0, 0, 0, dp(6));
        box.addView(btnExportBackup, bkpLp1);

        Button btnImportBackup = createStudioButton(tr("backup_import_btn"), Color.parseColor("#F59E0B"), Color.parseColor("#D97706"), Color.parseColor("#78350F"), Color.parseColor("#FDE68A"));
        btnImportBackup.setOnClickListener(v -> startBackupImport());
        LinearLayout.LayoutParams bkpLp2 = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(44));
        box.addView(btnImportBackup, bkpLp2);

        createStudioDialog(
                tr("options_title"),
                scroll,
                tr("save"),
                () -> {
                    langPref = langCodes[langSpinner.getSelectedItemPosition()];
                    currencySymbol = currCodes[currSpinner.getSelectedItemPosition()];
                    isDarkMode = darkSwitch.isChecked();
                    useScanner = scannerSwitch.isChecked();
                    usePrices = priceSwitch.isChecked();
                    try {
                        lowStockThreshold = Math.max(0, Integer.parseInt(threshInput.getText().toString().trim()));
                    } catch (Exception ignored) {}
                    shopName = shopInput.getText().toString().trim();
                    customLogoPath = tempCustomLogoPath;
                    smtpHost = hostInput.getText().toString().trim();
                    if (smtpHost.isEmpty()) smtpHost = "smtp.gmail.com";
                    smtpPort = portInput.getText().toString().trim();
                    if (smtpPort.isEmpty()) smtpPort = "587";
                    senderEmail = senderInput.getText().toString().trim();
                    senderAppPass = passInput.getText().toString().trim();
                    prefs.edit()
                            .putString("langPref", langPref)
                            .putString("currencySymbol", currencySymbol)
                            .putBoolean("darkMode", isDarkMode)
                            .putBoolean("useScanner", useScanner)
                            .putBoolean("usePrices", usePrices)
                            .putInt("lowStockThreshold", lowStockThreshold)
                            .putString("shopName", shopName)
                            .putString("customLogoPath", customLogoPath)
                            .putString("smtpHost", smtpHost)
                            .putString("smtpPort", smtpPort)
                            .putString("senderEmail", senderEmail)
                            .putString("senderAppPass", senderAppPass)
                            .apply();
                    applyThemeAndLang();
                },
                null, null, tr("cancel")
        ).show();
    }

    private void startBackupExport() {
        Intent intent = new Intent(Intent.ACTION_CREATE_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("application/json");
        intent.putExtra(Intent.EXTRA_TITLE, "OptiStock_Sauvegarde_" + new SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(new Date()) + ".json");
        startActivityForResult(intent, REQ_EXPORT_BACKUP);
    }

    private void generateBackupToUri(Uri uri) {
        try {
            saveData();
            JSONObject backup = new JSONObject();
            backup.put("version", 8);
            backup.put("exportedAt", System.currentTimeMillis());
            backup.put("inventory_json", prefs.getString("inventory_json", "[]"));
            backup.put("stocks_json", prefs.getString("stocks_json", "[]"));
            backup.put("cats_json", prefs.getString("cats_json", "[]"));
            backup.put("clients_json", prefs.getString("clients_json", "[]"));
            backup.put("history_json", prefs.getString("history_json", "[]"));
            backup.put("saved_receipts_json", prefs.getString("saved_receipts_json", "[]"));
            backup.put("currentStock", currentStock);
            backup.put("shopName", shopName);
            backup.put("customLogoPath", customLogoPath);
            backup.put("currencySymbol", currencySymbol);
            backup.put("smtpHost", smtpHost);
            backup.put("smtpPort", smtpPort);
            backup.put("senderEmail", senderEmail);
            backup.put("senderAppPass", senderAppPass);
            backup.put("lowStockThreshold", lowStockThreshold);

            JSONObject photosMap = new JSONObject();
            for (Product p : inventory) {
                if (p.imagePath != null && !p.imagePath.isEmpty()) {
                    String b64 = fileToBase64(p.imagePath);
                    if (!b64.isEmpty()) photosMap.put(p.imagePath, b64);
                }
            }
            if (customLogoPath != null && !customLogoPath.isEmpty()) {
                String b64 = fileToBase64(customLogoPath);
                if (!b64.isEmpty()) photosMap.put(customLogoPath, b64);
            }
            backup.put("photos_map", photosMap);

            OutputStream os = getContentResolver().openOutputStream(uri);
            if (os != null) {
                os.write(backup.toString().getBytes(StandardCharsets.UTF_8));
                os.close();
            }
            Toast.makeText(this, tr("backup_ok"), Toast.LENGTH_LONG).show();
        } catch (Exception e) {
            Toast.makeText(this, "Erreur sauvegarde : " + e.getMessage(), Toast.LENGTH_LONG).show();
        }
    }

    private void startBackupImport() {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("*/*");
        startActivityForResult(intent, REQ_IMPORT_BACKUP);
    }

    private void restoreBackupFromUri(Uri uri) {
        try {
            InputStream is = getContentResolver().openInputStream(uri);
            if (is == null) return;
            ByteArrayOutputStream baos = new ByteArrayOutputStream();
            byte[] buf = new byte[4096];
            int n;
            while ((n = is.read(buf)) != -1) baos.write(buf, 0, n);
            is.close();

            JSONObject backup = new JSONObject(baos.toString("UTF-8"));
            if (backup.has("photos_map")) {
                JSONObject photosMap = backup.getJSONObject("photos_map");
                Iterator<String> keys = photosMap.keys();
                while (keys.hasNext()) {
                    String fileName = keys.next();
                    String b64 = photosMap.optString(fileName, "");
                    if (!b64.isEmpty()) base64ToFile(b64, fileName);
                }
            }

            SharedPreferences.Editor ed = prefs.edit();
            if (backup.has("inventory_json")) ed.putString("inventory_json", backup.getString("inventory_json"));
            if (backup.has("stocks_json")) ed.putString("stocks_json", backup.getString("stocks_json"));
            if (backup.has("cats_json")) ed.putString("cats_json", backup.getString("cats_json"));
            if (backup.has("clients_json")) ed.putString("clients_json", backup.getString("clients_json"));
            if (backup.has("history_json")) ed.putString("history_json", backup.getString("history_json"));
            if (backup.has("saved_receipts_json")) ed.putString("saved_receipts_json", backup.getString("saved_receipts_json"));
            if (backup.has("currentStock")) ed.putString("currentStock", backup.getString("currentStock"));
            if (backup.has("shopName")) { shopName = backup.getString("shopName"); ed.putString("shopName", shopName); }
            if (backup.has("customLogoPath")) { customLogoPath = backup.getString("customLogoPath"); ed.putString("customLogoPath", customLogoPath); }
            if (backup.has("currencySymbol")) { currencySymbol = backup.getString("currencySymbol"); ed.putString("currencySymbol", currencySymbol); }
            if (backup.has("smtpHost")) { smtpHost = backup.getString("smtpHost"); ed.putString("smtpHost", smtpHost); }
            if (backup.has("smtpPort")) { smtpPort = backup.getString("smtpPort"); ed.putString("smtpPort", smtpPort); }
            if (backup.has("senderEmail")) { senderEmail = backup.getString("senderEmail"); ed.putString("senderEmail", senderEmail); }
            if (backup.has("senderAppPass")) { senderAppPass = backup.getString("senderAppPass"); ed.putString("senderAppPass", senderAppPass); }
            if (backup.has("lowStockThreshold")) { lowStockThreshold = backup.getInt("lowStockThreshold"); ed.putInt("lowStockThreshold", lowStockThreshold); }
            ed.apply();

            bitmapCache.clear();
            loadData();
            applyThemeAndLang();
            Toast.makeText(this, tr("restore_ok"), Toast.LENGTH_LONG).show();
        } catch (Exception e) {
            Toast.makeText(this, "Erreur restauration : " + e.getMessage(), Toast.LENGTH_LONG).show();
        }
    }

    // ==================== SCAN & TRANSACTIONS PRODUITS ====================

    private void handleEntryAction() {
        if (useScanner) {
            startBarcodeScan(true);
        } else {
            if (!isProUnlocked() && inventory.size() >= FREE_MAX_PRODUCTS) {
                showUpgradeProDialog(tr("limit_prod_msg"));
                return;
            }
            Product newProd = new Product();
            newProd.barcode = "";
            newProd.name = "";
            newProd.quantity = 0;
            newProd.imagePath = "";
            newProd.stockName = currentStock;
            if (!selectedCategoryFilter.equals("ALL") && categoriesList.contains(selectedCategoryFilter)) {
                newProd.category = selectedCategoryFilter;
            } else {
                newProd.category = categoriesList.isEmpty() ? tr("uncategorized") : categoriesList.get(0);
            }
            newProd.price = 0.0;
            showProductTransactionDialog(newProd, true, true, false);
        }
    }

    private void handleExitAction() {
        if (useScanner) {
            startBarcodeScan(false);
        } else {
            if (filteredInventory.isEmpty()) {
                Toast.makeText(this, tr("not_in_stock"), Toast.LENGTH_SHORT).show();
            } else {
                Toast.makeText(this, tr("tap_product_for_exit"), Toast.LENGTH_LONG).show();
            }
        }
    }

    private void startBarcodeScan(boolean isEntry) {
        GmsBarcodeScannerOptions options = new GmsBarcodeScannerOptions.Builder()
                .setBarcodeFormats(Barcode.FORMAT_ALL_FORMATS)
                .build();
        GmsBarcodeScanning.getClient(this, options).startScan()
                .addOnSuccessListener(barcode -> {
                    String rawValue = barcode.getRawValue();
                    if (rawValue != null && !rawValue.isEmpty()) {
                        vibrate();
                        handleScannedBarcode(rawValue.trim(), isEntry);
                    }
                })
                .addOnFailureListener(e -> showManualBarcodeDialog(isEntry));
    }

    private void showManualBarcodeDialog(boolean isEntry) {
        EditText input = createStyledInput("Ex: 3017620422003", "");
        input.setInputType(InputType.TYPE_CLASS_TEXT);
        createStudioDialog(
                tr("manual_code"),
                input,
                tr("save"),
                () -> {
                    String code = input.getText().toString().trim();
                    if (!code.isEmpty()) handleScannedBarcode(code, isEntry);
                },
                null, null, tr("cancel")
        ).show();
    }

    private void handleScannedBarcode(String barcode, boolean isEntry) {
        Product existingInStock = findProductInCurrentStock(barcode);
        if (existingInStock != null) {
            showProductTransactionDialog(existingInStock, isEntry, false, false);
        } else {
            if (!isEntry) {
                Toast.makeText(this, tr("not_in_stock"), Toast.LENGTH_LONG).show();
                return;
            }
            if (!isProUnlocked() && inventory.size() >= FREE_MAX_PRODUCTS) {
                showUpgradeProDialog(tr("limit_prod_msg"));
                return;
            }
            Product fromOtherStock = findProductAnywhere(barcode);
            if (fromOtherStock != null) {
                Product copy = new Product();
                copy.barcode = barcode;
                copy.name = fromOtherStock.name;
                copy.imagePath = fromOtherStock.imagePath;
                copy.category = fromOtherStock.category;
                copy.price = fromOtherStock.price;
                copy.stockName = currentStock;
                copy.quantity = 0;
                showProductTransactionDialog(copy, true, true, false);
            } else {
                fetchProductOnline(barcode);
            }
        }
    }

    private void fetchProductOnline(String barcode) {
        AlertDialog loadingDialog = new AlertDialog.Builder(this)
                .setMessage(tr("fetching") + "\n(" + barcode + ")")
                .setCancelable(false)
                .create();
        loadingDialog.show();

        executor.execute(() -> {
            String foundName = "", foundImgPath = "";
            String[] apis = {
                "https://world.openfoodfacts.org/api/v2/product/" + barcode + ".json",
                "https://world.openproductsfacts.org/api/v2/product/" + barcode + ".json"
            };
            for (String apiUrl : apis) {
                try {
                    HttpURLConnection conn = (HttpURLConnection) new URL(apiUrl).openConnection();
                    conn.setConnectTimeout(3000);
                    conn.setReadTimeout(3000);
                    if (conn.getResponseCode() == 200) {
                        InputStream is = conn.getInputStream();
                        ByteArrayOutputStream baos = new ByteArrayOutputStream();
                        byte[] buf = new byte[1024];
                        int n;
                        while ((n = is.read(buf)) != -1) baos.write(buf, 0, n);
                        JSONObject root = new JSONObject(baos.toString("UTF-8"));
                        if (root.optInt("status", 0) == 1 && root.has("product")) {
                            JSONObject prod = root.getJSONObject("product");
                            foundName = prod.optString("product_name_fr", "");
                            if (foundName.isEmpty()) foundName = prod.optString("product_name", "");
                            String imgUrl = prod.optString("image_front_small_url", "");
                            if (!imgUrl.isEmpty()) foundImgPath = downloadImageAndSave(imgUrl);
                            if (!foundName.isEmpty()) break;
                        }
                    }
                } catch (Exception ignored) {}
            }
            final String finalName = foundName, finalImgPath = foundImgPath;
            mainHandler.post(() -> {
                loadingDialog.dismiss();
                Product newProd = new Product();
                newProd.barcode = barcode;
                newProd.name = finalName;
                newProd.quantity = 0;
                newProd.imagePath = finalImgPath;
                newProd.stockName = currentStock;
                newProd.category = categoriesList.isEmpty() ? tr("uncategorized") : categoriesList.get(0);
                newProd.price = 0.0;
                showProductTransactionDialog(newProd, true, true, false);
            });
        });
    }

    private String downloadImageAndSave(String urlStr) {
        try {
            InputStream is = new URL(urlStr).openStream();
            Bitmap bmp = BitmapFactory.decodeStream(is);
            return bmp != null ? saveBitmapToInternalStorage(bmp) : "";
        } catch (Exception e) { return ""; }
    }

    private void addOrUpdateReceiptItem(String barcode, String name, int qtyRemoved, double unitPrice) {
        if (qtyRemoved <= 0) return;
        for (ReceiptItem item : currentReceipt) {
            if (item.barcode.equals(barcode) && Math.abs(item.unitPrice - unitPrice) < 0.001) {
                item.quantity += qtyRemoved;
                item.name = name;
                return;
            }
        }
        ReceiptItem newItem = new ReceiptItem();
        newItem.barcode = barcode;
        newItem.name = name;
        newItem.quantity = qtyRemoved;
        newItem.unitPrice = unitPrice;
        currentReceipt.add(newItem);
    }

    private void showProductTransactionDialog(Product product, boolean isEntry, boolean isNew, boolean fromListClick) {
        tempPhotoPath = product.imagePath != null ? product.imagePath : "";
        ScrollView scroll = new ScrollView(this);
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(box);

        AlertDialog[] dialogHolder = new AlertDialog[1];

        LinearLayout photoRow = new LinearLayout(this);
        photoRow.setOrientation(LinearLayout.HORIZONTAL);
        photoRow.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams pRowLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        pRowLp.setMargins(0, 0, 0, dp(10));

        currentPhotoPreview = new ImageView(this);
        currentPhotoPreview.setScaleType(ImageView.ScaleType.CENTER_CROP);
        currentPhotoPreview.setBackground(createRoundedBg(Color.parseColor("#091326"), dp(12), dp(1.5f), Color.parseColor("#38BDF8")));
        if (!tempPhotoPath.isEmpty()) {
            Bitmap b = loadBitmapFromInternalStorage(tempPhotoPath);
            if (b != null) currentPhotoPreview.setImageBitmap(b);
            else loadAppLogoInto(currentPhotoPreview);
        } else {
            loadAppLogoInto(currentPhotoPreview);
        }
        LinearLayout.LayoutParams imgLp = new LinearLayout.LayoutParams(dp(74), dp(74));
        imgLp.setMargins(0, 0, dp(14), 0);
        photoRow.addView(currentPhotoPreview, imgLp);

        LinearLayout codeAndCam = new LinearLayout(this);
        codeAndCam.setOrientation(LinearLayout.VERTICAL);
        TextView codeTv = new TextView(this);
        String dispCode = (product.barcode != null && !product.barcode.isEmpty()) ? product.barcode : "Auto";
        codeTv.setText("🏷️ " + dispCode + "\n📦 " + product.stockName + " (" + tr("current_stock") + product.quantity + ")");
        codeTv.setTextColor(Color.parseColor("#CBD5E1"));
        codeTv.setTextSize(12);
        codeTv.setPadding(0, 0, 0, dp(6));
        codeAndCam.addView(codeTv);

        LinearLayout camAndDelRow = new LinearLayout(this);
        camAndDelRow.setOrientation(LinearLayout.HORIZONTAL);

        Button btnCam = createStudioButton(tr("photo_btn"), Color.parseColor("#0EA5E9"), Color.parseColor("#0284C7"), Color.parseColor("#075985"), Color.parseColor("#7DD3FC"));
        btnCam.setTextSize(11f);
        btnCam.setOnClickListener(v -> {
            try { startActivityForResult(new Intent(MediaStore.ACTION_IMAGE_CAPTURE), REQ_TAKE_PHOTO); } catch (Exception ignored) {}
        });
        LinearLayout.LayoutParams camLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(36));
        camLp.setMargins(0, 0, dp(6), 0);
        camAndDelRow.addView(btnCam, camLp);

        if (!isNew) {
            Button btnTransfer = createStudioButton(tr("transfer_btn"), Color.parseColor("#6366F1"), Color.parseColor("#4F46E5"), Color.parseColor("#312E81"), Color.parseColor("#A5B4FC"));
            btnTransfer.setTextSize(11f);
            btnTransfer.setOnClickListener(v -> {
                if (dialogHolder[0] != null) dialogHolder[0].dismiss();
                showTransferStockDialog(product);
            });
            LinearLayout.LayoutParams trLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(36));
            trLp.setMargins(0, 0, dp(6), 0);
            camAndDelRow.addView(btnTransfer, trLp);

            Button btnDel = createStudioButton("🗑️", Color.parseColor("#EF4444"), Color.parseColor("#B91C1C"), Color.parseColor("#7F1D1D"), Color.parseColor("#FCA5A5"));
            btnDel.setTextSize(11f);
            btnDel.setPadding(dp(8), dp(2), dp(8), dp(6));
            btnDel.setOnClickListener(v -> {
                inventory.remove(product);
                saveData();
                filterList();
                if (dialogHolder[0] != null) dialogHolder[0].dismiss();
            });
            camAndDelRow.addView(btnDel, new LinearLayout.LayoutParams(dp(40), dp(36)));
        }

        codeAndCam.addView(camAndDelRow);
        photoRow.addView(codeAndCam);
        box.addView(photoRow, pRowLp);

        EditText nameInput = createStyledInput(tr("prod_name"), product.name);
        LinearLayout.LayoutParams nLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        nLp.setMargins(0, 0, 0, dp(6));
        box.addView(nameInput, nLp);

        EditText codeInput = createStyledInput(tr("code_opt_hint"), product.barcode);
        codeInput.setSingleLine(true);
        if (isNew && (product.barcode == null || product.barcode.isEmpty())) {
            box.addView(codeInput, nLp);
        }

        box.addView(createSectionLabel(tr("category_label")));

        Spinner catSpinner = new Spinner(this);
        List<String> spinnerCats = new ArrayList<>(categoriesList);
        spinnerCats.add(tr("new_cat_opt"));
        catSpinner.setAdapter(createStyledSpinnerAdapter(spinnerCats));
        catSpinner.setBackground(createRoundedBg(Color.parseColor("#091326"), dp(12), dp(1.5f), Color.parseColor("#2563EB")));
        int catIndex = categoriesList.indexOf(product.category);
        if (catIndex >= 0) catSpinner.setSelection(catIndex);

        EditText newCatInput = createStyledInput(tr("new_cat_hint"), "");
        newCatInput.setVisibility(View.GONE);

        catSpinner.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                newCatInput.setVisibility(position == spinnerCats.size() - 1 ? View.VISIBLE : View.GONE);
            }
            @Override public void onNothingSelected(AdapterView<?> parent) {}
        });
        box.addView(catSpinner);
        box.addView(newCatInput);

        EditText priceInput = createStyledInput("0.00", product.price > 0 ? String.valueOf(product.price) : "");
        priceInput.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        if (usePrices) {
            box.addView(createSectionLabel(tr("price_label") + " (" + currencySymbol + ")"));
            box.addView(priceInput);
        }

        box.addView(createSectionLabel(tr("qty_label")));

        EditText qtyInput = createStyledInput("1", "1");
        qtyInput.setInputType(InputType.TYPE_CLASS_NUMBER);
        qtyInput.setTextSize(20);
        qtyInput.setTypeface(null, Typeface.BOLD);
        qtyInput.setGravity(Gravity.CENTER);
        qtyInput.selectAll();
        LinearLayout.LayoutParams qInLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        qInLp.setMargins(0, 0, 0, dp(8));
        box.addView(qtyInput, qInLp);

        TextView liveExitTotalTv = new TextView(this);
        liveExitTotalTv.setTextSize(14);
        liveExitTotalTv.setTypeface(null, Typeface.BOLD);
        liveExitTotalTv.setTextColor(Color.WHITE);
        liveExitTotalTv.setGravity(Gravity.CENTER);
        liveExitTotalTv.setPadding(dp(12), dp(10), dp(12), dp(10));
        liveExitTotalTv.setBackground(createGradientBg(Color.parseColor("#DC2626"), Color.parseColor("#991B1B"), dp(12), dp(1), Color.parseColor("#FCA5A5")));
        LinearLayout.LayoutParams totalLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        totalLp.setMargins(0, dp(8), 0, dp(2));

        Runnable updateLiveTotal = () -> {
            if (!usePrices || (isEntry && !fromListClick)) {
                liveExitTotalTv.setVisibility(View.GONE);
                return;
            }
            liveExitTotalTv.setVisibility(View.VISIBLE);
            int q = 1; double pr = product.price;
            try { q = Integer.parseInt(qtyInput.getText().toString().trim()); } catch (Exception ignored) {}
            try { pr = Double.parseDouble(priceInput.getText().toString().trim().replace(",", ".")); } catch (Exception ignored) {}
            liveExitTotalTv.setText(tr("exit_total_live") + fmtMoney(Math.max(0, q) * Math.max(0, pr)));
        };

        LinearLayout quickBtns = new LinearLayout(this);
        quickBtns.setOrientation(LinearLayout.HORIZONTAL);
        int[] steps = {-1, 1, 5, 10, 50};
        for (int i = 0; i < steps.length; i++) {
            final int step = steps[i];
            Button b = createStudioButton(step > 0 ? "+" + step : String.valueOf(step), Color.parseColor("#2563EB"), Color.parseColor("#1D4ED8"), Color.parseColor("#1E3A8A"), Color.parseColor("#93C5FD"));
            b.setTextSize(12);
            b.setPadding(0, 0, 0, dp(4));
            b.setOnClickListener(v -> {
                int cur = 1;
                try { cur = Integer.parseInt(qtyInput.getText().toString().trim()); } catch (Exception ignored) {}
                qtyInput.setText(String.valueOf(Math.max(1, cur + step)));
                updateLiveTotal.run();
            });
            LinearLayout.LayoutParams stepLp = new LinearLayout.LayoutParams(0, dp(40), 1f);
            stepLp.setMargins(dp(2), 0, dp(2), 0);
            quickBtns.addView(b, stepLp);
        }
        box.addView(quickBtns);
        box.addView(liveExitTotalTv, totalLp);

        qtyInput.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) { updateLiveTotal.run(); }
            @Override public void afterTextChanged(Editable s) {}
        });
        priceInput.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) { updateLiveTotal.run(); }
            @Override public void afterTextChanged(Editable s) {}
        });
        updateLiveTotal.run();

        final boolean[] actionMode = {isEntry};
        Runnable commitTransaction = () -> {
            boolean doEntry = actionMode[0];
            String enteredCode = product.barcode != null ? product.barcode.trim() : "";
            if (isNew && enteredCode.isEmpty()) {
                enteredCode = codeInput.getText().toString().trim();
            }
            String enteredName = nameInput.getText().toString().trim();

            if (enteredCode.isEmpty()) {
                Product sameNameProd = findProductByNameInCurrentStock(enteredName);
                if (sameNameProd != null && isNew) {
                    enteredCode = sameNameProd.barcode;
                } else {
                    enteredCode = "REF-" + (System.currentTimeMillis() % 100000);
                }
            }
            if (enteredName.isEmpty()) enteredName = tr("unknown_prod") + " (" + enteredCode + ")";

            String chosenCat;
            if (catSpinner.getSelectedItemPosition() == spinnerCats.size() - 1) {
                chosenCat = newCatInput.getText().toString().trim();
                if (chosenCat.isEmpty()) chosenCat = tr("uncategorized");
                if (!categoriesList.contains(chosenCat)) categoriesList.add(chosenCat);
            } else {
                chosenCat = spinnerCats.get(catSpinner.getSelectedItemPosition());
            }

            int delta = 1;
            try { delta = Integer.parseInt(qtyInput.getText().toString().trim()); } catch (Exception ignored) {}

            double parsedPrice = product.price;
            if (usePrices) {
                try { parsedPrice = Double.parseDouble(priceInput.getText().toString().trim().replace(",", ".")); } catch (Exception ignored) {}
            }

            Product targetProduct = product;
            if (isNew) {
                Product existing = findProductInCurrentStock(enteredCode);
                if (existing != null) {
                    targetProduct = existing;
                } else {
                    if (!isProUnlocked() && inventory.size() >= FREE_MAX_PRODUCTS) {
                        showUpgradeProDialog(tr("limit_prod_msg"));
                        return;
                    }
                    targetProduct.barcode = enteredCode;
                    inventory.add(0, targetProduct);
                }
            }

            targetProduct.name = enteredName;
            if (!tempPhotoPath.isEmpty()) targetProduct.imagePath = tempPhotoPath;
            targetProduct.category = chosenCat;
            targetProduct.stockName = currentStock;
            if (usePrices) targetProduct.price = parsedPrice;

            if (doEntry) {
                int added = Math.max(0, delta);
                targetProduct.quantity += added;
                recordMovement("IN", targetProduct.barcode, targetProduct.name, targetProduct.category, added, currentStock, targetProduct.price);
            } else {
                int actualRemoved = Math.min(targetProduct.quantity, Math.max(0, delta));
                targetProduct.quantity = Math.max(0, targetProduct.quantity - delta);
                recordMovement("OUT", targetProduct.barcode, targetProduct.name, targetProduct.category, actualRemoved, currentStock, targetProduct.price);
                if (usePrices && actualRemoved > 0) {
                    lastExitTotal = actualRemoved * targetProduct.price;
                    addOrUpdateReceiptItem(targetProduct.barcode, targetProduct.name, actualRemoved, targetProduct.price);
                }
            }
            saveData();
            applyThemeAndLang();
        };

        String dialogTitle;
        if (fromListClick) {
            dialogTitle = "📦 " + (product.name != null && !product.name.isEmpty() ? product.name : tr("exit_title"));
            dialogHolder[0] = createStudioDialog(
                    dialogTitle,
                    scroll,
                    tr("action_exit"),
                    () -> { actionMode[0] = false; commitTransaction.run(); },
                    tr("action_entry"),
                    () -> { actionMode[0] = true; commitTransaction.run(); },
                    tr("cancel")
            );
        } else {
            dialogTitle = isEntry ? "🟢 " + tr("entry_title") : "🔴 " + tr("exit_title");
            dialogHolder[0] = createStudioDialog(
                    dialogTitle,
                    scroll,
                    isEntry ? tr("save") : tr("action_exit"),
                    () -> { actionMode[0] = isEntry; commitTransaction.run(); },
                    null, null,
                    tr("cancel")
            );
        }

        dialogHolder[0].show();
    }

    // ==================== CARTES PRODUITS ====================

    private class InventoryAdapter extends BaseAdapter {
        @Override public int getCount() { return filteredInventory.size(); }
        @Override public Object getItem(int position) { return filteredInventory.get(position); }
        @Override public long getItemId(int position) { return position; }

        @Override
        public View getView(int position, View convertView, ViewGroup parent) {
            Product p = filteredInventory.get(position);
            int c1 = isDarkMode ? Color.parseColor("#1E293B") : Color.parseColor("#FFFFFF");
            int c2 = isDarkMode ? Color.parseColor("#0F172A") : Color.parseColor("#F8FAFC");
            int borderColor = isDarkMode ? Color.parseColor("#2563EB") : Color.parseColor("#CBD5E1");
            int textColor = isDarkMode ? Color.parseColor("#F8FAFC") : Color.parseColor("#0F172A");
            int subTextColor = isDarkMode ? Color.parseColor("#94A3B8") : Color.parseColor("#475569");

            LinearLayout card = new LinearLayout(MainActivity.this);
            card.setOrientation(LinearLayout.HORIZONTAL);
            card.setGravity(Gravity.CENTER_VERTICAL);
            card.setPadding(dp(12), dp(11), dp(12), dp(11));
            card.setBackground(createGradientBg(c1, c2, dp(16), dp(1.5f), borderColor));
            elevate(card, 4);

            ImageView img = new ImageView(MainActivity.this);
            img.setScaleType(ImageView.ScaleType.CENTER_CROP);
            img.setBackground(createRoundedBg(Color.parseColor("#091326"), dp(12), dp(1), Color.parseColor("#38BDF8")));
            if (p.imagePath != null && !p.imagePath.isEmpty()) {
                Bitmap b = loadBitmapFromInternalStorage(p.imagePath);
                if (b != null) img.setImageBitmap(b);
                else loadHeaderBrandLogoInto(img);
            } else {
                loadHeaderBrandLogoInto(img);
            }
            LinearLayout.LayoutParams imgLp = new LinearLayout.LayoutParams(dp(56), dp(56));
            imgLp.setMargins(0, 0, dp(12), 0);
            card.addView(img, imgLp);

            LinearLayout info = new LinearLayout(MainActivity.this);
            info.setOrientation(LinearLayout.VERTICAL);

            TextView nameTv = new TextView(MainActivity.this);
            nameTv.setText(p.name);
            nameTv.setTextSize(15.5f);
            nameTv.setTypeface(null, Typeface.BOLD);
            nameTv.setTextColor(textColor);

            String meta = "📁 " + (p.category != null ? p.category : tr("uncategorized")) + "  •  🏷️ " + p.barcode;
            if (usePrices && p.price > 0) meta += "\n💶 " + fmtMoney(p.price) + " / u";
            TextView codeTv = new TextView(MainActivity.this);
            codeTv.setText(meta);
            codeTv.setTextSize(12);
            codeTv.setTextColor(subTextColor);

            info.addView(nameTv);
            info.addView(codeTv);
            card.addView(info, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

            TextView badge = new TextView(MainActivity.this);
            badge.setText(String.valueOf(p.quantity));
            badge.setTextSize(16);
            badge.setTypeface(null, Typeface.BOLD);
            badge.setTextColor(Color.WHITE);
            badge.setGravity(Gravity.CENTER);
            int bTop, bBot, bShad, bHigh;
            if (p.quantity == 0) {
                bTop = Color.parseColor("#EF4444"); bBot = Color.parseColor("#DC2626"); bShad = Color.parseColor("#7F1D1D"); bHigh = Color.parseColor("#FCA5A5");
            } else if (p.quantity <= lowStockThreshold) {
                bTop = Color.parseColor("#F59E0B"); bBot = Color.parseColor("#D97706"); bShad = Color.parseColor("#78350F"); bHigh = Color.parseColor("#FDE68A");
            } else {
                bTop = Color.parseColor("#10B981"); bBot = Color.parseColor("#059669"); bShad = Color.parseColor("#064E3B"); bHigh = Color.parseColor("#6EE7B7");
            }
            badge.setBackground(create3DButtonBg(bTop, bBot, bShad, bHigh, dp(12)));
            badge.setPadding(dp(14), dp(6), dp(14), dp(10));
            card.addView(badge);

            card.setOnClickListener(v -> showProductTransactionDialog(p, false, false, true));
            return card;
        }
    }

    private void filterList() {
        filteredInventory.clear();
        for (Product p : inventory) {
            if (!currentStock.equals(p.stockName)) continue;
            if (!selectedCategoryFilter.equals("ALL") && !selectedCategoryFilter.equals(p.category)) continue;
            if (onlyLowStockFilter && p.quantity > lowStockThreshold) continue;
            if (searchQuery.isEmpty()
                    || p.name.toLowerCase().contains(searchQuery)
                    || p.barcode.toLowerCase().contains(searchQuery)
                    || (p.category != null && p.category.toLowerCase().contains(searchQuery))) {
                filteredInventory.add(p);
            }
        }
        if (sortMode == 1) {
            Collections.sort(filteredInventory, (a, b) -> {
                String na = a.name != null ? a.name.toLowerCase() : "";
                String nb = b.name != null ? b.name.toLowerCase() : "";
                return na.compareTo(nb);
            });
        } else if (sortMode == 2) {
            Collections.sort(filteredInventory, (a, b) -> Integer.compare(a.quantity, b.quantity));
        }
        if (adapter != null) adapter.notifyDataSetChanged();
        updateStats();
    }

    private Product findProductInCurrentStock(String barcode) {
        for (Product p : inventory) if (p.barcode.equalsIgnoreCase(barcode) && currentStock.equals(p.stockName)) return p;
        return null;
    }

    private Product findProductByNameInCurrentStock(String name) {
        if (name == null || name.trim().isEmpty()) return null;
        for (Product p : inventory) {
            if (currentStock.equals(p.stockName) && p.name != null && p.name.equalsIgnoreCase(name.trim())) {
                return p;
            }
        }
        return null;
    }

    private Product findProductAnywhere(String barcode) {
        for (Product p : inventory) if (p.barcode.equalsIgnoreCase(barcode)) return p;
        return null;
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (resultCode != Activity.RESULT_OK || data == null) return;
        if (requestCode == REQ_EXPORT_STOCKS_PDF && data.getData() != null) {
            generateFilteredStocksPdfToUri(data.getData());
        } else if (requestCode == REQ_EXPORT_EXITS_PDF && data.getData() != null) {
            generateFilteredExitsPdfToUri(data.getData());
        } else if (requestCode == REQ_EXPORT_RECEIPTS_PERIOD_PDF && data.getData() != null) {
            generateReceiptsPeriodPdfToUri(data.getData());
        } else if (requestCode == REQ_CREATE_SINGLE_RECEIPT_PDF && data.getData() != null) {
            generateSingleReceiptPdfToUri(data.getData(), pendingReceiptDiscountVal, pendingReceiptDiscountPct);
        } else if (requestCode == REQ_EXPORT_BACKUP && data.getData() != null) {
            generateBackupToUri(data.getData());
        } else if (requestCode == REQ_IMPORT_BACKUP && data.getData() != null) {
            restoreBackupFromUri(data.getData());
        } else if (requestCode == REQ_EXPORT_HISTORY_CSV && data.getData() != null) {
            generateHistoryCsvToUri(data.getData());
        } else if (requestCode == REQ_IMPORT_CATALOG_CSV && data.getData() != null) {
            importCatalogFromCsvUri(data.getData());
        } else if (requestCode == REQ_EXPORT_SAMPLE_CSV && data.getData() != null) {
            generateSampleCsvToUri(data.getData());
        } else if (requestCode == REQ_PICK_CUSTOM_LOGO && data.getData() != null) {
            try {
                InputStream is = getContentResolver().openInputStream(data.getData());
                Bitmap bmp = BitmapFactory.decodeStream(is);
                if (is != null) is.close();
                if (bmp != null) {
                    tempCustomLogoPath = saveBitmapToInternalStorage(bmp);
                    customLogoPath = tempCustomLogoPath;
                    prefs.edit().putString("customLogoPath", customLogoPath).apply();
                    if (optionsLogoPreview != null) optionsLogoPreview.setImageBitmap(bmp);
                    applyThemeAndLang();
                }
            } catch (Exception ignored) {}
        } else if (requestCode == REQ_TAKE_PHOTO && data.getExtras() != null) {
            Bitmap photo = (Bitmap) data.getExtras().get("data");
            if (photo != null) {
                tempPhotoPath = saveBitmapToInternalStorage(photo);
                if (currentPhotoPreview != null) currentPhotoPreview.setImageBitmap(photo);
            }
        }
    }

    private void saveData() {
        try {
            JSONArray prodArr = new JSONArray();
            for (Product p : inventory) {
                JSONObject o = new JSONObject();
                o.put("barcode", p.barcode);
                o.put("name", p.name);
                o.put("quantity", p.quantity);
                o.put("imagePath", p.imagePath != null ? p.imagePath : "");
                o.put("stockName", p.stockName != null ? p.stockName : currentStock);
                o.put("category", p.category != null ? p.category : tr("uncategorized"));
                o.put("price", p.price);
                prodArr.put(o);
            }
            JSONArray stArr = new JSONArray();
            for (String s : stocksList) stArr.put(s);
            JSONArray catArr = new JSONArray();
            for (String c : categoriesList) catArr.put(c);
            JSONArray clientArr = new JSONArray();
            for (String em : clientEmails) clientArr.put(em);
            JSONArray recArr = new JSONArray();
            for (ReceiptItem ri : currentReceipt) {
                JSONObject ro = new JSONObject();
                ro.put("barcode", ri.barcode);
                ro.put("name", ri.name);
                ro.put("quantity", ri.quantity);
                ro.put("unitPrice", ri.unitPrice);
                recArr.put(ro);
            }
            JSONArray savedRecsArr = new JSONArray();
            for (SavedReceipt sr : savedReceiptsHistory) {
                JSONObject so = new JSONObject();
                so.put("timestamp", sr.timestamp);
                so.put("stockName", sr.stockName);
                so.put("totalAmount", sr.totalAmount);
                so.put("discountAmount", sr.discountAmount);
                so.put("receiptText", sr.receiptText);
                JSONArray itemsArr = new JSONArray();
                for (ReceiptItem ri : sr.items) {
                    JSONObject io = new JSONObject();
                    io.put("barcode", ri.barcode);
                    io.put("name", ri.name);
                    io.put("quantity", ri.quantity);
                    io.put("unitPrice", ri.unitPrice);
                    itemsArr.put(io);
                }
                so.put("items", itemsArr);
                savedRecsArr.put(so);
            }
            JSONArray histArr = new JSONArray();
            for (Movement m : movementsHistory) {
                JSONObject mo = new JSONObject();
                mo.put("timestamp", m.timestamp);
                mo.put("type", m.type);
                mo.put("barcode", m.barcode);
                mo.put("productName", m.productName);
                mo.put("category", m.category != null ? m.category : "");
                mo.put("quantity", m.quantity);
                mo.put("stockName", m.stockName);
                mo.put("unitPrice", m.unitPrice);
                histArr.put(mo);
            }
            prefs.edit()
                    .putString("inventory_json", prodArr.toString())
                    .putString("stocks_json", stArr.toString())
                    .putString("cats_json", catArr.toString())
                    .putString("clients_json", clientArr.toString())
                    .putString("receipt_json", recArr.toString())
                    .putString("saved_receipts_json", savedRecsArr.toString())
                    .putString("history_json", histArr.toString())
                    .putString("currentStock", currentStock)
                    .apply();
        } catch (Exception ignored) {}
    }

    private void loadData() {
        stocksList.clear();
        try {
            JSONArray stArr = new JSONArray(prefs.getString("stocks_json", "[]"));
            for (int i = 0; i < stArr.length(); i++) stocksList.add(stArr.getString(i));
        } catch (Exception ignored) {}
        if (stocksList.isEmpty()) stocksList.add("Stock Principal");
        currentStock = prefs.getString("currentStock", stocksList.get(0));
        if (!stocksList.contains(currentStock)) currentStock = stocksList.get(0);

        categoriesList.clear();
        try {
            JSONArray catArr = new JSONArray(prefs.getString("cats_json", "[]"));
            for (int i = 0; i < catArr.length(); i++) categoriesList.add(catArr.getString(i));
        } catch (Exception ignored) {}
        if (categoriesList.isEmpty()) {
            categoriesList.add(tr("uncategorized"));
            categoriesList.add("Alimentaire");
            categoriesList.add("Matériel");
        }

        clientEmails.clear();
        try {
            JSONArray clientArr = new JSONArray(prefs.getString("clients_json", "[]"));
            for (int i = 0; i < clientArr.length(); i++) clientEmails.add(clientArr.getString(i));
        } catch (Exception ignored) {}

        currentReceipt.clear();
        try {
            JSONArray recArr = new JSONArray(prefs.getString("receipt_json", "[]"));
            for (int i = 0; i < recArr.length(); i++) {
                JSONObject ro = recArr.getJSONObject(i);
                ReceiptItem ri = new ReceiptItem();
                ri.barcode = ro.optString("barcode", "");
                ri.name = ro.optString("name", "");
                ri.quantity = ro.optInt("quantity", 1);
                ri.unitPrice = ro.optDouble("unitPrice", 0.0);
                currentReceipt.add(ri);
            }
        } catch (Exception ignored) {}

        savedReceiptsHistory.clear();
        try {
            JSONArray sArr = new JSONArray(prefs.getString("saved_receipts_json", "[]"));
            for (int i = 0; i < sArr.length(); i++) {
                JSONObject so = sArr.getJSONObject(i);
                SavedReceipt sr = new SavedReceipt();
                sr.timestamp = so.optLong("timestamp", System.currentTimeMillis());
                sr.stockName = so.optString("stockName", stocksList.get(0));
                sr.totalAmount = so.optDouble("totalAmount", 0.0);
                sr.discountAmount = so.optDouble("discountAmount", 0.0);
                sr.receiptText = so.optString("receiptText", "");
                JSONArray itemsArr = so.optJSONArray("items");
                if (itemsArr != null) {
                    for (int j = 0; j < itemsArr.length(); j++) {
                        JSONObject io = itemsArr.getJSONObject(j);
                        ReceiptItem ri = new ReceiptItem();
                        ri.barcode = io.optString("barcode", "");
                        ri.name = io.optString("name", "");
                        ri.quantity = io.optInt("quantity", 1);
                        ri.unitPrice = io.optDouble("unitPrice", 0.0);
                        sr.items.add(ri);
                    }
                }
                savedReceiptsHistory.add(sr);
            }
        } catch (Exception ignored) {}

        movementsHistory.clear();
        try {
            JSONArray histArr = new JSONArray(prefs.getString("history_json", "[]"));
            for (int i = 0; i < histArr.length(); i++) {
                JSONObject mo = histArr.getJSONObject(i);
                Movement m = new Movement();
                m.timestamp = mo.optLong("timestamp", System.currentTimeMillis());
                m.type = mo.optString("type", "IN");
                m.barcode = mo.optString("barcode", "");
                m.productName = mo.optString("productName", "");
                m.category = mo.optString("category", "");
                m.quantity = mo.optInt("quantity", 0);
                m.stockName = mo.optString("stockName", stocksList.get(0));
                m.unitPrice = mo.optDouble("unitPrice", 0.0);
                movementsHistory.add(m);
            }
        } catch (Exception ignored) {}

        inventory.clear();
        boolean migratedLegacyPhotos = false;
        try {
            JSONArray arr = new JSONArray(prefs.getString("inventory_json", "[]"));
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.getJSONObject(i);
                Product p = new Product();
                p.barcode = o.optString("barcode", "");
                p.name = o.optString("name", "");
                p.quantity = o.optInt("quantity", 0);
                p.imagePath = o.optString("imagePath", "");
                String legacyB64 = o.optString("imageBase64", "");
                if (p.imagePath.isEmpty() && !legacyB64.isEmpty()) {
                    String newFile = "mig_" + i + "_" + System.currentTimeMillis() + ".jpg";
                    base64ToFile(legacyB64, newFile);
                    p.imagePath = newFile;
                    migratedLegacyPhotos = true;
                }
                p.stockName = o.optString("stockName", stocksList.get(0));
                p.category = o.optString("category", categoriesList.get(0));
                p.price = o.optDouble("price", 0.0);
                inventory.add(p);
            }
        } catch (Exception ignored) {}

        if (migratedLegacyPhotos) {
            saveData();
        }
    }

    private File getPhotosDir() {
        File dir = new File(getFilesDir(), "product_photos");
        if (!dir.exists()) dir.mkdirs();
        return dir;
    }

    private String saveBitmapToInternalStorage(Bitmap bitmap) {
        try {
            Bitmap scaled = Bitmap.createScaledBitmap(bitmap, 240, 240, true);
            String fileName = "img_" + System.currentTimeMillis() + "_" + (int)(Math.random() * 999) + ".jpg";
            File file = new File(getPhotosDir(), fileName);
            FileOutputStream fos = new FileOutputStream(file);
            scaled.compress(Bitmap.CompressFormat.JPEG, 85, fos);
            fos.flush();
            fos.close();
            bitmapCache.put(fileName, scaled);
            return fileName;
        } catch (Exception e) {
            return "";
        }
    }

    private Bitmap loadBitmapFromInternalStorage(String fileName) {
        if (fileName == null || fileName.isEmpty()) return null;
        if (bitmapCache.containsKey(fileName)) return bitmapCache.get(fileName);
        try {
            File file = new File(getPhotosDir(), fileName);
            if (!file.exists()) return null;
            Bitmap bmp = BitmapFactory.decodeFile(file.getAbsolutePath());
            if (bmp != null) bitmapCache.put(fileName, bmp);
            return bmp;
        } catch (Exception e) {
            return null;
        }
    }

    private String fileToBase64(String fileName) {
        try {
            File file = new File(getPhotosDir(), fileName);
            if (!file.exists()) return "";
            FileInputStream fis = new FileInputStream(file);
            ByteArrayOutputStream baos = new ByteArrayOutputStream();
            byte[] buf = new byte[4096];
            int n;
            while ((n = fis.read(buf)) != -1) baos.write(buf, 0, n);
            fis.close();
            return Base64.encodeToString(baos.toByteArray(), Base64.NO_WRAP);
        } catch (Exception e) {
            return "";
        }
    }

    private void base64ToFile(String b64, String fileName) {
        try {
            byte[] bytes = Base64.decode(b64, Base64.DEFAULT);
            File file = new File(getPhotosDir(), fileName);
            FileOutputStream fos = new FileOutputStream(file);
            fos.write(bytes);
            fos.flush();
            fos.close();
        } catch (Exception ignored) {}
    }

    private int dp(float val) {
        return (int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, val, getResources().getDisplayMetrics());
    }

    private void vibrate() {
        try {
            Vibrator v = (Vibrator) getSystemService(Context.VIBRATOR_SERVICE);
            if (v != null) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    v.vibrate(VibrationEffect.createOneShot(70, VibrationEffect.DEFAULT_AMPLITUDE));
                } else {
                    v.vibrate(70L);
                }
            }
        } catch (Exception ignored) {}
    }
}
