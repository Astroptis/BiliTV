package com.astroptis.bilitv.ui.login;

import android.graphics.Bitmap;
import android.os.Bundle;
import android.os.Handler;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;
import androidx.fragment.app.Fragment;
import com.astroptis.bilitv.R;
import com.astroptis.bilitv.api.AuthApi;
import com.astroptis.bilitv.net.ApiClient;
import com.astroptis.bilitv.store.TokenStore;
import com.astroptis.bilitv.ui.MainActivity;
import com.google.zxing.BarcodeFormat;
import com.google.zxing.EncodeHintType;
import com.google.zxing.common.BitMatrix;
import com.google.zxing.qrcode.QRCodeWriter;
import java.util.EnumMap;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import okhttp3.OkHttpClient;

public class LoginFragment extends Fragment {
    private final Handler handler = new Handler();
    private ExecutorService io;
    private AuthApi api;
    private volatile AuthApi.QrSession session;
    private volatile boolean stopped;

    private final Runnable pollLoop = new Runnable() {
        @Override public void run() {
            if (stopped) return;
            if (session == null) {
                handler.postDelayed(this, 500);
                return;
            }
            io.execute(pollOnce);
            handler.postDelayed(this, 2000);
        }
    };

    private final Runnable pollOnce = new Runnable() {
        @Override public void run() {
            try {
                final AuthApi.PollResult r = api.poll(session);
                if (stopped || !isAdded()) return;
                handler.post(new Runnable() {
                    @Override public void run() {
                        if (r.state == AuthApi.PollState.SUCCESS) {
                            TokenStore.save(requireContext(), r.account);
                            stopped = true;
                            ((MainActivity) requireActivity()).onLoginSuccess();
                        } else if (r.state == AuthApi.PollState.CANCELED) {
                            status("二维码已失效，请退出重进");
                        }
                    }
                });
            } catch (Exception ignored) {
            }
        }
    };

    public static LoginFragment newInstance() { return new LoginFragment(); }

    @Override public View onCreateView(LayoutInflater inf, ViewGroup parent, Bundle b) {
        stopped = false;
        View v = inf.inflate(R.layout.fragment_login, parent, false);
        View skip = v.findViewById(R.id.login_skip);
        skip.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View x) {
                stopped = true;
                ((MainActivity) requireActivity()).enterGuest();
            }
        });
        skip.requestFocus();
        OkHttpClient client = ApiClient.get();
        api = new AuthApi(client);
        io = Executors.newSingleThreadExecutor();
        io.execute(new Runnable() {
            @Override public void run() {
                try {
                    final AuthApi.QrSession qrSession = api.createQr();
                    session = qrSession;
                    final Bitmap bmp = encode(qrSession.url, 720);
                    handler.post(new Runnable() {
                        @Override public void run() {
                            if (stopped || getView() == null) return;
                            ImageView qr = getView().findViewById(R.id.login_qr);
                            qr.setImageBitmap(bmp);
                        }
                    });
                } catch (final Exception e) {
                    handler.post(new Runnable() {
                        @Override public void run() {
                            status("获取二维码失败：" + e.getMessage());
                        }
                    });
                }
            }
        });
        handler.postDelayed(pollLoop, 1000);
        return v;
    }

    private void status(String s) {
        View v = getView();
        if (v == null) return;
        TextView t = v.findViewById(R.id.login_status);
        t.setText(s);
    }

    static Bitmap encode(String content, int size) {
        try {
            Map<EncodeHintType, Object> hints = new EnumMap<>(EncodeHintType.class);
            hints.put(EncodeHintType.CHARACTER_SET, "UTF-8");
            hints.put(EncodeHintType.MARGIN, 1);
            BitMatrix m = new QRCodeWriter().encode(content,
                    BarcodeFormat.QR_CODE, size, size, hints);
            Bitmap bmp = Bitmap.createBitmap(size, size, Bitmap.Config.RGB_565);
            int[] pixels = new int[size * size];
            for (int y = 0; y < size; y++) {
                int offset = y * size;
                for (int x = 0; x < size; x++) {
                    pixels[offset + x] = m.get(x, y) ? 0xFF000000 : 0xFFFFFFFF;
                }
            }
            bmp.setPixels(pixels, 0, size, 0, 0, size, size);
            return bmp;
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }

    @Override public void onDestroyView() {
        stopped = true;
        handler.removeCallbacksAndMessages(null);
        if (io != null) io.shutdown();
        super.onDestroyView();
    }
}
