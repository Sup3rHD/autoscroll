package it.autoscroll;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.provider.Settings;
import android.util.TypedValue;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

public class MainActivity extends Activity {

    private TextView status;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        int pad = dp(20);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(pad, pad, pad, pad);

        TextView title = new TextView(this);
        title.setText("AutoScroll");
        title.setTextSize(28);
        root.addView(title);

        status = new TextView(this);
        status.setTextSize(16);
        status.setPadding(0, dp(8), 0, dp(16));
        root.addView(status);

        TextView help = new TextView(this);
        help.setTextSize(15);
        help.setText(
                "Come attivarla (una volta sola):\n\n"
              + "1. Tocca \"Info app\" → menu ⋮ in alto a destra → \"Consenti impostazioni con restrizioni\" "
              + "(serve su HyperOS / Android 13+ perché l'app non viene dal Play Store).\n\n"
              + "2. Tocca \"Impostazioni Accessibilità\" → App scaricate → AutoScroll → attiva.\n\n"
              + "3. Compare un pannellino sul bordo destro:\n"
              + "   ⠿  trascina per spostarlo\n"
              + "   ▶  avvia / metti in pausa\n"
              + "   + −  velocità da 1 a 10\n"
              + "   LENTO / SALTO  scorrimento continuo per leggere, oppure un salto ogni tot secondi (reel, video)\n"
              + "   ✕  nasconde il pannello (lo riapri da qui)\n\n"
              + "Se tocchi lo schermo mentre scorre, riparte da sola dopo un attimo.");
        root.addView(help);

        root.addView(button("Info app (impostazioni con restrizioni)", () ->
                startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                        Uri.parse("package:" + getPackageName())))));
        root.addView(button("Impostazioni Accessibilità", () ->
                startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))));
        root.addView(button("Mostra / nascondi pannello", () -> {
            if (AutoScrollService.instance == null) {
                Toast.makeText(this, "Attiva prima AutoScroll in Accessibilità", Toast.LENGTH_LONG).show();
            } else {
                AutoScrollService.instance.togglePanel();
            }
        }));

        ScrollView sv = new ScrollView(this);
        sv.addView(root);
        setContentView(sv);
    }

    @Override
    protected void onResume() {
        super.onResume();
        status.setText(AutoScrollService.instance != null
                ? "✅ Servizio attivo"
                : "⚠️ Servizio non attivo: segui i passi qui sotto");
    }

    private Button button(String text, Runnable r) {
        Button btn = new Button(this);
        btn.setText(text);
        btn.setAllCaps(false);
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        p.topMargin = dp(12);
        btn.setLayoutParams(p);
        btn.setOnClickListener(v -> r.run());
        return btn;
    }

    private int dp(float v) {
        return (int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v,
                getResources().getDisplayMetrics());
    }
}
