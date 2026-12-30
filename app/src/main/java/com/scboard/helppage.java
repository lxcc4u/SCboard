package com.scboard;

import android.app.Activity;
import android.app.Dialog;
import android.transition.TransitionManager;
import android.view.KeyEvent;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

final class HelpPage {
    private static final String[][] ID = {
        {"Cara mengaktifkan SCboard?", "Buka Get started, aktifkan SCboard, lalu pilih sebagai keyboard."},
        {"Cara ganti ke keyboard lain?", "Pilih keyboard lain lewat pemilih keyboard HP. Get started akan muncul lagi."},
        {"Cara ganti tema keyboard?", "Pilih di bagian Theme. Tema aplikasi tetap liquid glass."},
        {"Apa beda mode Liquid Glass?", "Regular standar, Clear paling bening, Frosted buram, Tinted berwarna."},
        {"Cara atur tinggi keyboard?", "Geser slider Keyboard height."},
        {"Cara menyalakan salju?", "Aktifkan Keyboard snow, lalu atur Snow speed."},
        {"Cara atur animasi keyboard?", "Geser Animation speed. 0% paling lambat, 100% paling cepat."},
        {"Kenapa blur tidak muncul?", "Matikan penghemat baterai atau nyalakan window blur di opsi developer."},
        {"Cara update aplikasi?", "Tekan ikon update di kanan atas."},
        {"Cara lapor bug atau minta fitur?", "Pakai tombol email developer di bawah."}
    };

    private static final String[][] EN = {
        {"How do I enable SCboard?", "Open Get started, turn SCboard on, then select it as your keyboard."},
        {"How do I switch keyboards?", "Pick another one in the phone’s keyboard picker. Get started will show again."},
        {"How do I change the keyboard theme?", "Choose one under Theme. The app itself stays liquid glass."},
        {"What are the Liquid Glass modes?", "Regular is standard, Clear is the most transparent, Frosted is blurred, Tinted is colored."},
        {"How do I change keyboard height?", "Drag the Keyboard height slider."},
        {"How do I turn on snow?", "Enable Keyboard snow, then set Snow speed."},
        {"How do I set keyboard animation?", "Drag Animation speed. 0% is slowest, 100% is fastest."},
        {"Why is there no blur?", "Turn off battery saver or enable window blur in Developer options."},
        {"How do I update the app?", "Tap the update icon at the top."},
        {"How do I report a bug or request a feature?", "Use the developer email buttons below."}
    };

    private static final String FR = "Activer SCboard ?|Ouvrez Get started, activez SCboard puis choisissez ce clavier.|Changer de clavier ?|Sélectionnez un autre clavier dans le sélecteur du téléphone.|Changer le thème ?|Dans Theme. L’application reste en verre liquide.|Les modes Liquid Glass ?|Regular est standard, Clear transparent, Frosted flou, Tinted coloré.|Hauteur du clavier ?|Faites glisser Keyboard height.|Activer la neige ?|Activez Keyboard snow puis réglez Snow speed.|Régler l’animation ?|Animation speed : 0 % lent, 100 % rapide.|Pas de flou ?|Coupez l’économiseur ou activez le flou dans les options développeur.|Mettre à jour ?|Touchez l’icône de mise à jour en haut.|Signaler un bug ?|Utilisez les boutons email en bas.|Aide|Email : signaler un bug|Email : proposer une idée";
    private static final String ES = "¿Cómo activar SCboard?|Abre Get started, activa SCboard y selecciónalo.|¿Cómo cambiar de teclado?|Elige otro en el selector del teléfono.|¿Cómo cambiar el tema?|En Theme. La app sigue en vidrio líquido.|¿Modos de Liquid Glass?|Regular es normal, Clear transparente, Frosted borroso, Tinted con color.|¿Altura del teclado?|Desliza Keyboard height.|¿Cómo activar la nieve?|Activa Keyboard snow y ajusta Snow speed.|¿Ajustar la animación?|Animation speed: 0 % lento, 100 % rápido.|¿Sin desenfoque?|Quita el ahorro de batería o activa el desenfoque en opciones de desarrollador.|¿Cómo actualizar?|Toca el icono de actualizar arriba.|¿Reportar un error?|Usa los botones de correo de abajo.|Ayuda|Correo: reportar error|Correo: pedir función";
    private static final String JA = "SCboard を有効にするには？|Get started を開き、有効にして選択します。|キーボードを切り替えるには？|端末のキーボード選択で別のものを選びます。|テーマを変えるには？|Theme で選びます。アプリはリキッドグラスのままです。|Liquid Glass のモードは？|Regular は標準、Clear は透明、Frosted はぼかし、Tinted は色付き。|高さを変えるには？|Keyboard height を動かします。|雪を表示するには？|Keyboard snow をオンにして Snow speed を調整します。|アニメーションの調整は？|Animation speed：0% は遅く、100% は速い。|ぼかしが出ないのは？|省電力を切るか、開発者向けオプションでぼかしを有効にします。|更新するには？|上の更新アイコンを押します。|不具合の報告は？|下のメールボタンを使います。|ヘルプ|メール：不具合を報告|メール：機能を要望";
    private static final String RU = "Как включить SCboard?|Откройте Get started, включите и выберите SCboard.|Как сменить клавиатуру?|Выберите другую в меню клавиатур телефона.|Как сменить тему?|В разделе Theme. Приложение остаётся стеклянным.|Режимы Liquid Glass?|Regular обычный, Clear прозрачный, Frosted матовый, Tinted цветной.|Как менять высоту?|Двигайте Keyboard height.|Как включить снег?|Включите Keyboard snow и задайте Snow speed.|Как настроить анимацию?|Animation speed: 0% медленно, 100% быстро.|Нет размытия?|Выключите энергосбережение или включите размытие в настройках разработчика.|Как обновить?|Нажмите значок обновления сверху.|Как сообщить об ошибке?|Используйте кнопки почты ниже.|Помощь|Почта: сообщить об ошибке|Почта: предложить функцию";
    private static final String ZH = "如何启用 SCboard？|打开 Get started，启用并选择 SCboard。|如何切换键盘？|在手机的输入法选择器中选择其他键盘。|如何更换主题？|在 Theme 中选择。应用保持液态玻璃。|Liquid Glass 有哪些模式？|Regular 标准，Clear 最透明，Frosted 磨砂，Tinted 带颜色。|如何调整高度？|拖动 Keyboard height。|如何开启雪花？|打开 Keyboard snow，再调整 Snow speed。|如何调整动画？|Animation speed：0% 最慢，100% 最快。|为什么没有模糊？|关闭省电模式，或在开发者选项中启用模糊。|如何更新应用？|点击顶部的更新图标。|如何反馈问题？|使用下方的邮件按钮。|帮助|邮件：报告问题|邮件：功能建议";
    private static final String AR = "كيف أفعّل SCboard؟|افتح Get started وفعّله ثم اختره.|كيف أبدّل لوحة المفاتيح؟|اختر أخرى من منتقي لوحات المفاتيح.|كيف أغيّر السمة؟|من Theme. يبقى التطبيق زجاجيًا.|ما أوضاع Liquid Glass؟|Regular عادي، Clear شفاف، Frosted ضبابي، Tinted ملوّن.|كيف أغيّر الارتفاع؟|اسحب Keyboard height.|كيف أشغّل الثلج؟|فعّل Keyboard snow واضبط Snow speed.|كيف أضبط الحركة؟|Animation speed: ‏0% أبطأ و100% أسرع.|لماذا لا يوجد تمويه؟|أوقف توفير البطارية أو فعّل التمويه من خيارات المطور.|كيف أحدّث التطبيق؟|اضغط أيقونة التحديث بالأعلى.|كيف أبلّغ عن خطأ؟|استخدم أزرار البريد أدناه.|المساعدة|البريد: الإبلاغ عن خطأ|البريد: طلب ميزة";

    private static String[][] pairs(String raw) {
        String[] p = raw.split("\\|");
        String[][] out = new String[10][];
        for (int i = 0; i < 10; i++) out[i] = new String[]{p[i * 2], p[i * 2 + 1]};
        return out;
    }

    static void show(Activity a, Skin s, Runnable bug) {
        Smooth.force(a);
        Dialog dialog = new Dialog(a, android.R.style.Theme_Translucent_NoTitleBar);
        dialog.getWindow().setWindowAnimations(0);
        LinearLayout list = new LinearLayout(a);
        list.setOrientation(LinearLayout.VERTICAL);
        list.setPadding(Ui.dp(a, 18), Ui.dp(a, 44), Ui.dp(a, 18), Ui.dp(a, 32));
        ScrollView page = new ScrollView(a);
        page.setVerticalScrollBarEnabled(false);
        page.setBackgroundColor(0xFF000000);
        page.addView(list);
        View behind = a.findViewById(android.R.id.content);
        dialog.setOnDismissListener(d -> {
            if (behind.getAlpha() < 1f) Fade.back(behind);
        });
        Runnable close = () -> {
            Fade.back(behind);
            Fade.leave(page, dialog::dismiss);
        };
        String code = L.code(a);
        boolean id = code.equals("id");
        String raw = code.equals("fr") ? FR : code.equals("es") ? ES : code.equals("ja") ? JA : code.equals("ru") ? RU : code.equals("zh") ? ZH : code.equals("ar") ? AR : null;
        String[] extra = raw == null ? null : raw.split("\\|");
        View back = Ui.back(a, s.text);
        Ui.press(back);
        back.setOnClickListener(v -> close.run());
        list.addView(back, new LinearLayout.LayoutParams(Ui.dp(a, 48), Ui.dp(a, 48)));
        TextView title = Ui.text(a, s, extra != null ? extra[20] : id ? "Bantuan" : "Help", 24f, s.text);
        title.setPadding(Ui.dp(a, 8), Ui.dp(a, 8), 0, Ui.dp(a, 4));
        list.addView(title);
        String[][] all = raw != null ? pairs(raw) : id ? ID : EN;
        for (int n = 0; n < all.length; n++) {
            String[] q = {all[n][0], all[n][1]};
            for (String word : new String[]{"Get started", "Keyboard height", "Keyboard snow", "Snow speed", "Animation speed", "Theme"}) {
                q[0] = q[0].replace(word, L.t(a, word));
                q[1] = q[1].replace(word, L.t(a, word));
            }
            TextView answer = Ui.text(a, s, q[1], 14f, s.sub);
            answer.setPadding(Ui.dp(a, 18), Ui.dp(a, 4), Ui.dp(a, 18), Ui.dp(a, 10));
            answer.setVisibility(View.GONE);
            LinearLayout row = new LinearLayout(a);
            row.setGravity(android.view.Gravity.CENTER_VERTICAL);
            row.setPadding(Ui.dp(a, 18), Ui.dp(a, 16), Ui.dp(a, 18), Ui.dp(a, 16));
            row.setBackground(Ui.card(a, s, 28));
            row.addView(Ui.text(a, s, q[0], 15f, s.text), new LinearLayout.LayoutParams(0, -2, 1f));
            TextView arrow = Ui.text(a, s, "\u203a", 24f, s.text);
            arrow.setGravity(android.view.Gravity.CENTER);
            row.addView(arrow, new LinearLayout.LayoutParams(Ui.dp(a, 28), Ui.dp(a, 28)));
            Ui.press(row);
            row.setOnClickListener(v -> {
                boolean open = answer.getVisibility() == View.GONE;
                TransitionManager.beginDelayedTransition(list, new android.transition.AutoTransition().setDuration(280));
                answer.setVisibility(open ? View.VISIBLE : View.GONE);
                arrow.animate().rotation(open ? 90f : 0f).setDuration(280).start();
            });
            LinearLayout.LayoutParams gap = new LinearLayout.LayoutParams(-1, -2);
            gap.topMargin = Ui.dp(a, 10);
            list.addView(row, gap);
            list.addView(answer);
        }
        TextView mail = item(a, s, "Contact Developer", 16f, bug);
        mail.setBackground(Ui.solid(a, 0xFFFFFFFF, 28));
        mail.setTextColor(0xFF000000);
        mail.getPaint().setFakeBoldText(true);
        mail.setGravity(android.view.Gravity.CENTER);
        ((LinearLayout.LayoutParams) mail.getLayoutParams()).topMargin = Ui.dp(a, 28);
        list.addView(mail);
        TextView address = Ui.text(a, s, "ror43376@gmail.com", 13f, s.sub);
        address.setGravity(android.view.Gravity.CENTER);
        address.setPadding(0, Ui.dp(a, 10), 0, Ui.dp(a, 16));
        address.setTextIsSelectable(true);
        list.addView(address);
        dialog.setContentView(page);
        dialog.setOnKeyListener((d, key, event) -> {
            if (key != KeyEvent.KEYCODE_BACK) return false;
            if (event.getAction() == KeyEvent.ACTION_UP) close.run();
            return true;
        });
        page.setAlpha(0f);
        dialog.getWindow().setWindowAnimations(0);
        dialog.show();
        if (android.os.Build.VERSION.SDK_INT >= 33) dialog.getOnBackInvokedDispatcher().registerOnBackInvokedCallback(android.window.OnBackInvokedDispatcher.PRIORITY_DEFAULT, close::run);
        Fade.leave(behind, () -> {
        });
        Fade.enter(page, 0);
    }

    private static TextView item(Activity a, Skin s, String text, float size, Runnable act) {
        TextView t = Ui.text(a, s, text, size, s.text);
        t.setPadding(Ui.dp(a, 18), Ui.dp(a, 16), Ui.dp(a, 18), Ui.dp(a, 16));
        t.setBackground(Ui.card(a, s, 28));
        LinearLayout.LayoutParams at = new LinearLayout.LayoutParams(-1, -2);
        at.topMargin = Ui.dp(a, 10);
        t.setLayoutParams(at);
        Ui.press(t);
        t.setOnClickListener(v -> act.run());
        return t;
    }
}
