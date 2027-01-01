package org.telegram.ui;

import android.Manifest;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.os.Build;
import android.os.Bundle;
import android.util.Log;
import android.util.Base64;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.Utilities;
import org.telegram.messenger.BuildVars;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.R;
import org.telegram.messenger.TelegramQRCodeWriter;
import org.telegram.tgnet.ConnectionsManager;
import org.telegram.tgnet.RequestDelegate;
import org.telegram.tgnet.SerializedData;
import org.telegram.tgnet.TLObject;
import org.telegram.tgnet.TLRPC;
import org.telegram.tlgen.*;
import org.telegram.tgnet.tl.TL_account;
import org.telegram.ui.ActionBar.BottomSheet;
import org.telegram.ui.ActionIntroActivity;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.ActionBar.ThemeBind;
import org.telegram.ui.Components.LayoutHelper;

/**
 * Login-by-QR sheet: shows a QR (auth.exportLoginToken) and can also scan a QR
 * from camera or gallery (CameraScanActivity) to import a login token.
 */
public class QRLoginSheet extends BottomSheet {

    private final LoginActivity activity;
    private final ImageView qrImageView;
    private final ProgressBar progressBar;
    private final TextView statusView;
    private final TextView scanButton;
    private boolean scanning;
    private boolean finished;
    private int loginDcId;
    private long qrExpires;
    private static QRLoginSheet currentSheet;

    private final Runnable pollRunnable = new Runnable() {
        @Override
        public void run() {
            if (scanning || finished) {
                return;
            }
            requestToken(0);
        }
    };

    public static void show(LoginActivity loginActivity) {
        if (loginActivity == null || loginActivity.getParentActivity() == null) {
            return;
        }
        QRLoginSheet sheet = new QRLoginSheet(loginActivity);
        currentSheet = sheet;
        sheet.show();
    }

    private QRLoginSheet(LoginActivity loginActivity) {
        super(loginActivity.getParentActivity(), false);
        activity = loginActivity;

        LinearLayout linearLayout = new LinearLayout(getContext());
        linearLayout.setOrientation(LinearLayout.VERTICAL);

        TextView titleView = new TextView(getContext());
        titleView.setGravity(Gravity.CENTER);
        titleView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 20);
        titleView.setTypeface(AndroidUtilities.bold());
        titleView.setText(LocaleController.getString(R.string.LoginByQRCodeTitle));
        ThemeBind.textColor(titleView, Theme.key_dialogTextBlack);
        linearLayout.addView(titleView, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.CENTER_HORIZONTAL, 24, 24, 24, 0));

        TextView descriptionView = new TextView(getContext());
        descriptionView.setGravity(Gravity.CENTER);
        descriptionView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14);
        descriptionView.setLineSpacing(AndroidUtilities.dp(2), 1.0f);
        descriptionView.setText(LocaleController.getString(R.string.LoginByQRCodeDescription));
        ThemeBind.textColor(descriptionView, Theme.key_dialogTextGray2);
        linearLayout.addView(descriptionView, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.CENTER_HORIZONTAL, 32, 8, 32, 0));

        qrImageView = new ImageView(getContext());
        qrImageView.setScaleType(ImageView.ScaleType.FIT_CENTER);
        linearLayout.addView(qrImageView, LayoutHelper.createLinear(220, 220, Gravity.CENTER_HORIZONTAL, 0, 24, 0, 0));

        progressBar = new ProgressBar(getContext());
        linearLayout.addView(progressBar, LayoutHelper.createLinear(32, 32, Gravity.CENTER_HORIZONTAL, 0, 24, 0, 0));

        statusView = new TextView(getContext());
        statusView.setGravity(Gravity.CENTER);
        statusView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14);
        statusView.setText(LocaleController.getString(R.string.LoginByQRCodeWaiting));
        ThemeBind.textColor(statusView, Theme.key_dialogTextGray2);
        linearLayout.addView(statusView, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.CENTER_HORIZONTAL, 32, 12, 32, 0));

        scanButton = new TextView(getContext());
        scanButton.setPadding(AndroidUtilities.dp(34), 0, AndroidUtilities.dp(34), 0);
        scanButton.setGravity(Gravity.CENTER);
        scanButton.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14);
        scanButton.setTypeface(AndroidUtilities.bold());
        scanButton.setText(LocaleController.getString(R.string.LoginByQRCodeScan));
        ThemeBind.textColor(scanButton, Theme.key_featuredStickers_buttonText);
        scanButton.setBackground(Theme.createSimpleSelectorRoundRectDrawable(AndroidUtilities.dp(6), Theme.getColor(Theme.key_featuredStickers_addButton), Theme.getColor(Theme.key_featuredStickers_addButtonPressed)));
        scanButton.setOnClickListener(v -> openScanner());
        linearLayout.addView(scanButton, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 48, 0, 16, 20, 16, 16));

        View spacer = new View(getContext());
        linearLayout.addView(spacer, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 8));

        setCustomView(linearLayout);
        setApplyBottomPadding(true);

        requestToken(0);
    }

    @Override
    public void dismiss() {
        super.dismiss();
        if (currentSheet == this) {
            currentSheet = null;
        }
    }

    public static void onCameraPermissionResult(boolean granted) {
        QRLoginSheet sheet = currentSheet;
        if (sheet == null || !granted) {
            return;
        }
        sheet.openScanner();
    }

    private void requestToken(int dcId) {
        if (finished) {
            return;
        }
        TLMethod_auth_exportLoginToken req = new TLMethod_auth_exportLoginToken();
        req.api_id = BuildVars.APP_ID;
        req.api_hash = BuildVars.APP_HASH;
        ConnectionsManager connectionsManager = activity.getConnectionsManager();
        int flags = ConnectionsManager.RequestFlagWithoutLogin | ConnectionsManager.RequestFlagEnableUnauthorized;
        Log.d("QRLogin", "exportLoginToken dc=" + dcId + " current=" + connectionsManager.getCurrentDatacenterId());
        connectionsManager.sendRequest(req, this::onTokenResponse, flags);
    }

    private void onTokenResponse(TLObject response, TLRPC.TL_error error) {
        AndroidUtilities.runOnUIThread(() -> {
            if (finished || scanning) {
                return;
            }
            if (error != null) {
                Log.d("QRLogin", "export error " + error.text + " code=" + error.code);
                if (error.text != null && error.text.contains("SESSION_PASSWORD_NEEDED")) {
                    handlePasswordNeeded();
                    return;
                }
                showError(error.text);
                return;
            }
            if (response == null) {
                showError(null);
                return;
            }
            Log.d("QRLogin", "export response " + response.getClass().getSimpleName());
            if (response instanceof TLGen_auth_LoginToken_loginToken) {
                TLGen_auth_LoginToken_loginToken token = (TLGen_auth_LoginToken_loginToken) response;
                long now = System.currentTimeMillis() / 1000;
                boolean needRedraw = qrExpires == 0 || now >= qrExpires - 5;
                if (needRedraw) {
                    qrExpires = token.expires;
                    drawQrCode(token);
                }
                AndroidUtilities.cancelRunOnUIThread(pollRunnable);
                long delay;
                if (needRedraw) {
                    delay = Math.max(3, Math.min(60, token.expires - now - 5));
                } else {
                    delay = 4;
                }
                Log.d("QRLogin", "refresh in " + delay + "s redraw=" + needRedraw + " expires=" + token.expires);
                AndroidUtilities.runOnUIThread(pollRunnable, delay * 1000);
            } else if (response instanceof TLGen_auth_LoginToken_loginTokenMigrateTo) {
                int dcId = ((TLGen_auth_LoginToken_loginTokenMigrateTo) response).dc_id;
                Log.d("QRLogin", "migrate to dc " + dcId);
                loginDcId = dcId;
                activity.getConnectionsManager().setDefaultDatacenterId(dcId);
                requestToken(0);
            } else if (response instanceof TLGen_auth_LoginToken_loginTokenSuccess) {
                handleSuccess(((TLGen_auth_LoginToken_loginTokenSuccess) response).authorization);
            }
        });
    }

    private void handlePasswordNeeded() {
        TLMethod_account_getPassword req = new TLMethod_account_getPassword();
        int flags = ConnectionsManager.RequestFlagEnableUnauthorized | ConnectionsManager.RequestFlagWithoutLogin;
        android.util.Log.d("QRLogin", "requesting password on dc " + loginDcId);
        RequestDelegate passwordDelegate = (response, error) -> AndroidUtilities.runOnUIThread(() -> {
            if (finished) {
                return;
            }
            if (error != null || !(response instanceof TLGen_account_Password)) {
                showError(error == null ? null : error.text);
                return;
            }
            TLGen_account_Password password = (TLGen_account_Password) response;
            if (!TwoStepVerificationActivity.canHandleCurrentPassword(password, true)) {
                showError(null);
                return;
            }
            Bundle bundle = new Bundle();
            SerializedData data = new SerializedData(password.getObjectSize());
            password.serializeToStream(data);
            bundle.putString("password", Utilities.bytesToHex(data.toByteArray()));
            finished = true;
            AndroidUtilities.cancelRunOnUIThread(pollRunnable);
            dismiss();
            activity.openPasswordPage(bundle);
        });
        activity.getConnectionsManager().sendRequest(req, passwordDelegate, flags);
    }

    private void drawQrCode(TLGen_auth_LoginToken_loginToken token) {
        try {
            String encoded = Base64.encodeToString(token.token, Base64.URL_SAFE | Base64.NO_WRAP);
            String link = "tg://login?token=" + encoded;
            Bitmap bitmap = new TelegramQRCodeWriter().encode(link, 220, 220, null, null);
            qrImageView.setImageBitmap(bitmap);
            qrImageView.setVisibility(View.VISIBLE);
            progressBar.setVisibility(View.GONE);
            statusView.setText(LocaleController.getString(R.string.LoginByQRCodeWaiting));
            finished = false;
            if (qrExpires == 0) {
                qrExpires = System.currentTimeMillis() / 1000 + 30;
            }
        } catch (Exception e) {
            FileLog.e(e);
            showError(null);
        }
    }

    private void handleSuccess(TLGen_auth_Authorization authorization) {
        Log.d("QRLogin", "success auth=" + (authorization == null ? "null" : authorization.getClass().getSimpleName()));
        if (finished) {
            return;
        }
        if (authorization instanceof TLGen_auth_Authorization_authorization) {
            finished = true;
            AndroidUtilities.cancelRunOnUIThread(pollRunnable);
            dismiss();
            activity.onAuthSuccess((TLGen_auth_Authorization_authorization) authorization);
        } else if (authorization instanceof TLGen_auth_Authorization_authorizationSignUpRequired) {
            showError(LocaleController.getString(R.string.ErrorOccurred));
        } else {
            showError(LocaleController.getString(R.string.ErrorOccurred));
        }
    }

    private void showError(String text) {
        AndroidUtilities.cancelRunOnUIThread(pollRunnable);
        progressBar.setVisibility(View.GONE);
        String message = LocaleController.getString(R.string.ErrorOccurred);
        if (text != null && !text.isEmpty()) {
            message = message + "\n" + text;
        }
        statusView.setText(message);
    }

    private void openScanner() {
        if (Build.VERSION.SDK_INT >= 23) {
            LoginActivity parent = activity;
            if (parent.getParentActivity() == null) {
                return;
            }
            if (parent.getParentActivity().checkSelfPermission(Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
                parent.getParentActivity().requestPermissions(new String[]{Manifest.permission.CAMERA}, ActionIntroActivity.CAMERA_PERMISSION_REQUEST_CODE);
                return;
            }
        }
        scanning = true;
        AndroidUtilities.cancelRunOnUIThread(pollRunnable);
        CameraScanActivity.showAsSheet(activity, true, CameraScanActivity.TYPE_QR_LOGIN, new CameraScanActivity.CameraScanActivityDelegate() {
            private boolean consumed;

            @Override
            public boolean processQr(String link, Runnable onLoadEnd) {
                consumed = false;
                AndroidUtilities.runOnUIThread(() -> {
                    try {
                        if (link == null || !link.startsWith("tg://login?token=")) {
                            throw new IllegalArgumentException("not a login token");
                        }
                        String code = link.substring("tg://login?token=".length());
                        code = code.replaceAll("/", "_");
                        code = code.replaceAll("\\+", "-");
                        byte[] token = Base64.decode(code, Base64.URL_SAFE);
                        TLMethod_auth_importLoginToken req = new TLMethod_auth_importLoginToken();
                        req.token = token;
                        int flags = ConnectionsManager.RequestFlagWithoutLogin | ConnectionsManager.RequestFlagEnableUnauthorized;
                        activity.getConnectionsManager().sendRequest(req, (response, error) -> AndroidUtilities.runOnUIThread(() -> {
                            scanning = false;
                            if (error != null) {
                                if (error.text != null && error.text.contains("SESSION_PASSWORD_NEEDED")) {
                                    handlePasswordNeeded();
                                } else {
                                    showError(error.text);
                                }
                            } else if (response instanceof TLGen_auth_LoginToken_loginTokenSuccess) {
                                handleSuccess(((TLGen_auth_LoginToken_loginTokenSuccess) response).authorization);
                            } else if (response instanceof TLGen_auth_LoginToken_loginToken) {
                                scanning = false;
                                requestToken(0);
                            } else {
                                showError(null);
                            }
                            onLoadEnd.run();
                        }), flags);
                    } catch (Exception e) {
                        FileLog.e(e);
                        scanning = false;
                        AndroidUtilities.runOnUIThread(() -> {
                            showError(LocaleController.getString(R.string.LoginByQRCodeInvalid));
                            onLoadEnd.run();
                        });
                    }
                }, 750);
                return true;
            }

            @Override
            public void onDismiss() {
                if (!consumed) {
                    scanning = false;
                    if (!finished) {
                        requestToken(0);
                    }
                }
            }
        });
    }
}
