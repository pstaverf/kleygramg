package org.telegram.ui;

import android.content.Context;
import android.text.InputFilter;
import android.text.InputType;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.HolaGramAuth;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.EditTextBoldCursor;
import org.telegram.ui.Components.LayoutHelper;

/**
 * HolaGram login: the virtual number and the code delivered by our own bot.
 * Replaces Telegram's phone/code login while HolaGram has no MTProto account of its own.
 */
public class HolaGramLoginActivity extends BaseFragment {

    private static final int STEP_NUMBER = 0;
    private static final int STEP_CODE = 1;
    private static final int STEP_DONE = 2;

    private TextView subtitleView;
    private EditTextBoldCursor numberField;
    private EditTextBoldCursor codeField;
    private TextView codeNoteView;
    private TextView statusView;
    private TextView primaryButton;
    private TextView resendButton;
    private TextView changeNumberButton;
    private TextView logoutButton;
    private TextView footerTextView;

    private int step = HolaGramAuth.isLoggedIn() ? STEP_DONE : STEP_NUMBER;
    private String pendingNumber = "";
    private long resendAvailableAt;
    private boolean busy;

    private final Runnable cooldownTick = new Runnable() {
        @Override
        public void run() {
            if (resendButton == null) {
                return;
            }
            int seconds = (int) ((resendAvailableAt - System.currentTimeMillis() + 999) / 1000);
            if (seconds > 0) {
                resendButton.setText("Отправить код ещё раз через " + seconds + " с");
                resendButton.setAlpha(0.5f);
                AndroidUtilities.runOnUIThread(this, 1000);
            } else {
                resendButton.setText("Отправить код ещё раз");
                resendButton.setAlpha(1f);
            }
        }
    };

    @Override
    protected View createView(Context context) {
        actionBar.setAddToContainer(false);

        FrameLayout root = new FrameLayout(context);
        root.setBackgroundColor(Theme.getColor(Theme.key_windowBackgroundWhite));

        ScrollView scrollView = new ScrollView(context);
        scrollView.setFillViewport(true);
        root.addView(scrollView, LayoutHelper.createFrameMatchParent());

        LinearLayout column = new LinearLayout(context);
        column.setOrientation(LinearLayout.VERTICAL);
        int side = 26;
        int top = 40 + (AndroidUtilities.isTablet() ? 0 : AndroidUtilities.statusBarHeight);
        column.setPadding(AndroidUtilities.dp(side), AndroidUtilities.dp(top), AndroidUtilities.dp(side), AndroidUtilities.dp(28));
        scrollView.addView(column, LayoutHelper.createScroll(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.TOP));

        TextView titleView = new TextView(context);
        titleView.setText("HolaGram");
        titleView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 34);
        titleView.setTypeface(AndroidUtilities.bold());
        titleView.setGravity(Gravity.CENTER_HORIZONTAL);
        titleView.setTextColor(Theme.getColor(Theme.key_featuredStickers_addButton));
        column.addView(titleView, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

        subtitleView = new TextView(context);
        subtitleView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14);
        subtitleView.setGravity(Gravity.CENTER_HORIZONTAL);
        subtitleView.setLineSpacing(AndroidUtilities.dp(2), 1f);
        subtitleView.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteGrayText));
        column.addView(subtitleView, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 10, 0, 0));

        numberField = createField(context, "+1 415 555 0123", InputType.TYPE_CLASS_PHONE, 0);
        column.addView(numberField, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 26, 0, 0));

        codeField = createField(context, "Код из Telegram", InputType.TYPE_CLASS_NUMBER, 6);
        codeField.setLetterSpacing(0.35f);
        column.addView(codeField, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 18, 0, 0));

        codeNoteView = new TextView(context);
        codeNoteView.setText("Код отправлен в чат с ботом в Telegram. Он действует 5 минут.");
        codeNoteView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13);
        codeNoteView.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteGrayText));
        column.addView(codeNoteView, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 8, 0, 0));

        statusView = new TextView(context);
        statusView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14);
        statusView.setLineSpacing(AndroidUtilities.dp(2), 1f);
        statusView.setVisibility(View.GONE);
        column.addView(statusView, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 14, 0, 0));

        primaryButton = createButton(context, true);
        column.addView(primaryButton, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 22, 0, 0));

        resendButton = createButton(context, false);
        column.addView(resendButton, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 6, 0, 0));

        changeNumberButton = createButton(context, false);
        changeNumberButton.setText("Другой номер");
        column.addView(changeNumberButton, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 6, 0, 0));

        logoutButton = createButton(context, false);
        logoutButton.setText("Выйти из аккаунта");
        column.addView(logoutButton, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 6, 0, 0));

        footerTextView = new TextView(context);
        footerTextView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12);
        footerTextView.setGravity(Gravity.CENTER_HORIZONTAL);
        footerTextView.setLineSpacing(AndroidUtilities.dp(2), 1f);
        footerTextView.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteGrayText4));
        footerTextView.setText("Номер выдаёт бот HolaGram в Telegram: /start → «Получить номер». Это внутренний номер HolaGram, а не ваш телефон.");
        column.addView(footerTextView, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 24, 0, 0));

        primaryButton.setOnClickListener(v -> {
            if (busy) {
                return;
            }
            if (step == STEP_NUMBER) {
                submitNumber();
            } else if (step == STEP_CODE) {
                submitCode();
            }
        });
        resendButton.setOnClickListener(v -> {
            if (!busy && System.currentTimeMillis() >= resendAvailableAt && step == STEP_CODE) {
                submitNumber();
            }
        });
        changeNumberButton.setOnClickListener(v -> {
            step = STEP_NUMBER;
            pendingNumber = "";
            codeField.setText("");
            statusView.setVisibility(View.GONE);
            applyStep();
            numberField.requestFocus();
            AndroidUtilities.showKeyboard(numberField);
        });
        logoutButton.setOnClickListener(v -> {
            HolaGramAuth.logout();
            step = STEP_NUMBER;
            pendingNumber = "";
            codeField.setText("");
            resendAvailableAt = 0;
            applyStep();
        });
        numberField.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_DONE || actionId == EditorInfo.IME_ACTION_NEXT) {
                submitNumber();
                return true;
            }
            return false;
        });
        codeField.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_DONE || actionId == EditorInfo.IME_ACTION_NEXT) {
                submitCode();
                return true;
            }
            return false;
        });

        fragmentView = root;
        applyStep();
        return root;
    }

    private EditTextBoldCursor createField(Context context, String hint, int inputType, int maxLength) {
        EditTextBoldCursor field = new EditTextBoldCursor(context);
        field.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 18);
        field.setHint(hint);
        field.setHintTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteHintText));
        field.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteBlackText));
        field.setSingleLine(true);
        field.setInputType(inputType);
        field.setImeOptions(EditorInfo.IME_ACTION_DONE);
        field.setBackground(Theme.createEditTextDrawable(context, false));
        field.setCursorColor(Theme.getColor(Theme.key_windowBackgroundWhiteBlackText));
        field.setCursorSize(AndroidUtilities.dp(20));
        field.setCursorWidth(1.5f);
        field.setPadding(0, AndroidUtilities.dp(8), 0, AndroidUtilities.dp(8));
        field.setLineColors(
                Theme.getColor(Theme.key_windowBackgroundWhiteInputField),
                Theme.getColor(Theme.key_windowBackgroundWhiteInputFieldActivated),
                Theme.getColor(Theme.key_text_RedRegular));
        if (maxLength > 0) {
            field.setFilters(new InputFilter[]{new InputFilter.LengthFilter(maxLength)});
        }
        return field;
    }

    private TextView createButton(Context context, boolean primary) {
        TextView button = new TextView(context);
        button.setGravity(Gravity.CENTER);
        button.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 16);
        button.setTypeface(AndroidUtilities.bold());
        button.setPadding(0, AndroidUtilities.dp(14), 0, AndroidUtilities.dp(14));
        if (primary) {
            button.setTextColor(0xffffffff);
            button.setBackground(Theme.createSimpleSelectorRoundRectDrawable(
                    AndroidUtilities.dp(10),
                    Theme.getColor(Theme.key_featuredStickers_addButton),
                    Theme.getColor(Theme.key_featuredStickers_addButtonPressed)));
        } else {
            button.setTextColor(Theme.getColor(Theme.key_featuredStickers_addButton));
        }
        return button;
    }

    private void applyStep() {
        boolean numberStep = step == STEP_NUMBER;
        boolean codeStep = step == STEP_CODE;
        boolean doneStep = step == STEP_DONE;

        numberField.setVisibility(numberStep ? View.VISIBLE : View.GONE);
        codeField.setVisibility(codeStep ? View.VISIBLE : View.GONE);
        codeNoteView.setVisibility(codeStep ? View.VISIBLE : View.GONE);
        primaryButton.setVisibility(doneStep ? View.GONE : View.VISIBLE);
        resendButton.setVisibility(codeStep ? View.VISIBLE : View.GONE);
        changeNumberButton.setVisibility(codeStep ? View.VISIBLE : View.GONE);
        logoutButton.setVisibility(doneStep ? View.VISIBLE : View.GONE);
        statusView.setVisibility(View.GONE);
        footerTextView.setVisibility(doneStep ? View.GONE : View.VISIBLE);

        if (numberStep) {
            subtitleView.setText("Введите номер, который выдал вам бот HolaGram в Telegram.");
            primaryButton.setText("Получить код");
            numberField.setText(pendingNumber);
        } else if (codeStep) {
            subtitleView.setText("Код отправлен в Telegram. Введите его ниже.");
            primaryButton.setText("Войти");
            codeField.requestFocus();
            AndroidUtilities.showKeyboard(codeField);
        } else {
            subtitleView.setText("Вы вошли в HolaGram");
            primaryButton.setText("Войти");
        }

        if (doneStep) {
            showStatus("Ваш номер: " + HolaGramAuth.getNumberPretty(), false);
        }

        AndroidUtilities.cancelRunOnUIThread(cooldownTick);
        if (resendAvailableAt > System.currentTimeMillis()) {
            AndroidUtilities.runOnUIThread(cooldownTick);
        } else {
            resendButton.setText("Отправить код ещё раз");
            resendButton.setAlpha(1f);
        }
    }

    private void startCooldown(long delayMs) {
        resendAvailableAt = System.currentTimeMillis() + delayMs;
        AndroidUtilities.cancelRunOnUIThread(cooldownTick);
        AndroidUtilities.runOnUIThread(cooldownTick);
    }

    private void submitNumber() {
        String number = numberField.getText().toString().trim();
        if (number.replaceAll("\\D", "").length() < 10) {
            showStatus("Введите номер вида +1 415 555 0123.", true);
            return;
        }
        pendingNumber = number;
        setBusy(true, "Отправляем код…");
        HolaGramAuth.requestCode(number, result -> {
            setBusy(false, null);
            if (result.ok) {
                step = STEP_CODE;
                codeField.setText("");
                startCooldown(Math.max(1, result.resendAfter) * 1000L);
                applyStep();
            } else if ("TOO_SOON".equals(result.error)) {
                step = STEP_CODE;
                startCooldown(Math.max(1, result.retryAfter) * 1000L);
                applyStep();
                showStatus(result.message, true);
            } else {
                showStatus(fallback(result), true);
            }
        });
    }

    private void submitCode() {
        String code = codeField.getText().toString().trim();
        if (code.length() < 6) {
            showStatus("Введите код из 6 цифр.", true);
            return;
        }
        String number = pendingNumber;
        setBusy(true, "Проверяем код…");
        HolaGramAuth.verifyCode(number, code, result -> {
            setBusy(false, null);
            if (result.ok) {
                step = STEP_DONE;
                applyStep();
            } else {
                if ("CODE_EXPIRED".equals(result.error) || "TOO_MANY_ATTEMPTS".equals(result.error)) {
                    codeField.setText("");
                }
                showStatus(fallback(result), true);
            }
        });
    }

    private String fallback(HolaGramAuth.Result result) {
        if (!TextUtils.isEmpty(result.message)) {
            return result.message;
        }
        if ("NUMBER_NOT_FOUND".equals(result.error)) {
            return "Такого номера нет. Откройте бота в Telegram, отправьте /start и нажмите «Получить номер».";
        }
        return "Что-то пошло не так. Попробуйте ещё раз.";
    }

    private void setBusy(boolean value, String buttonText) {
        busy = value;
        primaryButton.setEnabled(!value);
        primaryButton.setAlpha(value ? 0.5f : 1f);
        if (buttonText != null) {
            primaryButton.setText(buttonText);
        } else if (step == STEP_NUMBER) {
            primaryButton.setText("Получить код");
        } else if (step == STEP_CODE) {
            primaryButton.setText("Войти");
        }
    }

    private void showStatus(String text, boolean error) {
        if (statusView == null) {
            return;
        }
        statusView.setText(text);
        statusView.setTextColor(Theme.getColor(error ? Theme.key_text_RedRegular : Theme.key_windowBackgroundWhiteGrayText));
        statusView.setVisibility(TextUtils.isEmpty(text) ? View.GONE : View.VISIBLE);
    }

    @Override
    public void onFragmentDestroy() {
        AndroidUtilities.cancelRunOnUIThread(cooldownTick);
        super.onFragmentDestroy();
    }
}
