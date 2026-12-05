package com.tazer.tvarm;

import android.app.Activity;
import android.os.Bundle;

/** Invisible. Run once after install: starts the 15-min checks and arms the listener, waiting up to 60 s for
 *  the TV's "Allow USB debugging?" prompt the first time. Then the boot receiver takes over. */
public class ArmActivity extends Activity {
    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        Arm.schedule(this);
        new Thread(() -> {
            try { Arm.ensure(this, 60_000); } catch (Exception e) { }
            runOnUiThread(this::finish);
        }).start();
    }
}
