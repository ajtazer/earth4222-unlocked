package com.tazer.tvarm;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.os.SystemClock;
import android.util.Base64;

import java.io.BufferedInputStream;
import java.io.BufferedReader;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.math.BigInteger;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.security.KeyFactory;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.interfaces.RSAPublicKey;
import java.security.spec.PKCS8EncodedKeySpec;
import java.security.spec.X509EncodedKeySpec;
import java.util.Arrays;

import javax.crypto.Cipher;

/**
 * At boot and every 15 min: if the key listener on :8099 doesn't answer, start it (same command as router/tv-arm.sh).
 * An app can't press keys in other apps, so it runs the command as the shell user through the TV's own adbd on
 * localhost:5555, with its own RSA key (approved once on the TV: "Allow USB debugging?" -> Always allow).
 */
public class Arm extends BroadcastReceiver {
    static final String CHECK = "com.tazer.tvarm.CHECK";
    static final String CMD = "pkill -f '^nc -L -p 8099'; nohup nc -L -p 8099 sh /data/local/tmp/tvkey.sh </dev/null >/dev/null 2>&1 & sleep 1";

    @Override public void onReceive(final Context c, Intent i) {
        if (!CHECK.equals(i.getAction())) schedule(c);  // boot: (re)start the 15-min checks
        final PendingResult r = goAsync();  // a receiver gets ~10 s; the next check retries if adbd isn't up yet
        new Thread(() -> { try { ensure(c, 8000); } catch (Exception e) { } r.finish(); }).start();
    }

    static void schedule(Context c) {
        PendingIntent p = PendingIntent.getBroadcast(c, 0, new Intent(c, Arm.class).setAction(CHECK), PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        ((AlarmManager) c.getSystemService(Context.ALARM_SERVICE)).setInexactRepeating(
            AlarmManager.ELAPSED_REALTIME, SystemClock.elapsedRealtime() + 60_000, AlarmManager.INTERVAL_FIFTEEN_MINUTES, p);
    }

    static void ensure(Context c, long budgetMs) throws Exception {
        long end = SystemClock.elapsedRealtime() + budgetMs;
        while (!listening()) {
            long left = end - SystemClock.elapsedRealtime();
            if (left <= 0) return;
            try { shell(c, CMD, (int) Math.max(2000, left)); } catch (Exception e) { Thread.sleep(1000); }
        }
    }

    static boolean listening() {
        try (Socket s = new Socket()) {
            s.connect(new InetSocketAddress("127.0.0.1", 8099), 1000);
            s.setSoTimeout(5000);
            s.getOutputStream().write("ping\n".getBytes());
            return "ok".equals(new BufferedReader(new InputStreamReader(s.getInputStream())).readLine());
        } catch (Exception e) { return false; }
    }

    // ---- minimal ADB client: CNXN, AUTH (signature, else public key), one shell: stream ----
    static final int CNXN = 0x4e584e43, AUTH = 0x48545541, OPEN = 0x4e45504f, OKAY = 0x59414b4f, CLSE = 0x45534c43, WRTE = 0x45545257;
    static final class Msg { int cmd, a0; byte[] d; }

    static void shell(Context c, String cmd, int timeoutMs) throws Exception {
        KeyPair k = key(c);
        try (Socket s = new Socket()) {
            s.connect(new InetSocketAddress("127.0.0.1", 5555), 2000);
            s.setSoTimeout(timeoutMs);
            DataInputStream in = new DataInputStream(new BufferedInputStream(s.getInputStream()));
            OutputStream o = s.getOutputStream();
            send(o, CNXN, 0x01000000, 4096, "host::tvarm\0".getBytes());
            Msg m; int auths = 0;
            while ((m = recv(in)).cmd != CNXN) {
                if (m.cmd != AUTH || ++auths > 3) throw new IOException("adb refused");
                if (auths == 1) send(o, AUTH, 2, 0, sign(k, m.d));  // token -> signed with our key
                else send(o, AUTH, 3, 0, (pubkey(k) + " tvarm@tv\0").getBytes());  // key unknown: TV asks to allow it
            }
            send(o, OPEN, 1, 0, ("shell:" + cmd + "\0").getBytes());
            while (true) {
                m = recv(in);
                if (m.cmd == WRTE) send(o, OKAY, 1, m.a0, new byte[0]);
                else if (m.cmd == CLSE) { send(o, CLSE, 1, m.a0, new byte[0]); return; }
            }
        }
    }

    static void send(OutputStream o, int cmd, int a0, int a1, byte[] d) throws IOException {
        int sum = 0; for (byte x : d) sum += x & 0xff;
        ByteBuffer b = ByteBuffer.allocate(24 + d.length).order(ByteOrder.LITTLE_ENDIAN);
        b.putInt(cmd).putInt(a0).putInt(a1).putInt(d.length).putInt(sum).putInt(~cmd).put(d);
        o.write(b.array()); o.flush();
    }

    static Msg recv(DataInputStream in) throws IOException {
        byte[] h = new byte[24]; in.readFully(h);
        ByteBuffer b = ByteBuffer.wrap(h).order(ByteOrder.LITTLE_ENDIAN);
        Msg m = new Msg(); m.cmd = b.getInt(); m.a0 = b.getInt(); b.getInt();
        m.d = new byte[b.getInt()]; in.readFully(m.d);
        return m;
    }

    // adbd verifies an RSA PKCS#1 v1.5 signature of the 20-byte token as if it were a SHA-1 digest
    static byte[] sign(KeyPair k, byte[] token) throws Exception {
        byte[] block = new byte[256];
        Arrays.fill(block, (byte) 0xff); block[0] = 0; block[1] = 1;
        byte[] sha1 = {0x30, 0x21, 0x30, 0x09, 0x06, 0x05, 0x2b, 0x0e, 0x03, 0x02, 0x1a, 0x05, 0x00, 0x04, 0x14};
        int at = 256 - token.length - sha1.length;
        block[at - 1] = 0;
        System.arraycopy(sha1, 0, block, at, sha1.length);
        System.arraycopy(token, 0, block, 256 - token.length, token.length);
        Cipher ci = Cipher.getInstance("RSA/ECB/NoPadding");
        ci.init(Cipher.ENCRYPT_MODE, k.getPrivate());
        return ci.doFinal(block);
    }

    // adb's public key format: words, -1/n mod 2^32, n and R^2 mod n as little-endian 32-bit words, exponent
    static String pubkey(KeyPair k) {
        RSAPublicKey p = (RSAPublicKey) k.getPublic();
        BigInteger n = p.getModulus(), r32 = BigInteger.ONE.shiftLeft(32);
        ByteBuffer b = ByteBuffer.allocate(524).order(ByteOrder.LITTLE_ENDIAN);
        b.putInt(64).putInt(r32.subtract(n.mod(r32).modInverse(r32)).intValue());
        words(b, n); words(b, BigInteger.ONE.shiftLeft(4096).mod(n));
        b.putInt(p.getPublicExponent().intValue());
        return Base64.encodeToString(b.array(), Base64.NO_WRAP);
    }

    static void words(ByteBuffer b, BigInteger x) {
        for (int i = 0; i < 64; i++) { b.putInt(x.intValue()); x = x.shiftRight(32); }
    }

    static synchronized KeyPair key(Context c) throws Exception {
        File f = new File(c.getFilesDir(), "adbkey");
        KeyFactory kf = KeyFactory.getInstance("RSA");
        if (f.exists()) {
            try (DataInputStream in = new DataInputStream(new FileInputStream(f))) {
                byte[] pub = new byte[in.readInt()]; in.readFully(pub);
                byte[] pri = new byte[in.readInt()]; in.readFully(pri);
                return new KeyPair(kf.generatePublic(new X509EncodedKeySpec(pub)), kf.generatePrivate(new PKCS8EncodedKeySpec(pri)));
            }
        }
        KeyPairGenerator g = KeyPairGenerator.getInstance("RSA"); g.initialize(2048);
        KeyPair k = g.generateKeyPair();
        try (DataOutputStream o = new DataOutputStream(new FileOutputStream(f))) {
            byte[] pub = k.getPublic().getEncoded(), pri = k.getPrivate().getEncoded();
            o.writeInt(pub.length); o.write(pub); o.writeInt(pri.length); o.write(pri);
        }
        return k;
    }
}
