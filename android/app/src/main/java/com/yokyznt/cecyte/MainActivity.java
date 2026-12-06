package com.yokyznt.cecyte;

import android.os.Bundle;

import com.getcapacitor.BridgeActivity;

public class MainActivity extends BridgeActivity {
    @Override
    public void onCreate(Bundle savedInstanceState) {
        registerPlugin(RegistroPlugin.class);
        registerPlugin(WidgetHorarioPlugin.class);
        super.onCreate(savedInstanceState);
    }

    @Override
    public void onResume() {
        super.onResume();
        Actualizador.revisar(this, "cecyte");
    }
}
