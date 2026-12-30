package com.astroptis.bilitv.ui.input;

import android.app.AlertDialog;
import android.content.Context;
import android.content.DialogInterface;
import android.view.WindowManager;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;

/** 使用电视自带输入法（系统 IME）的文本输入对话框。 */
public final class SystemInputDialog {
    public interface OnSubmit { void onSubmit(String text); }

    public static void show(final Context ctx, String title, String initial,
                            final OnSubmit onSubmit) {
        final EditText edit = new EditText(ctx);
        edit.setText(initial == null ? "" : initial);
        edit.setSingleLine(true);
        edit.setSelection(edit.getText().length());
        final AlertDialog dialog = new AlertDialog.Builder(ctx)
                .setTitle(title)
                .setView(edit)
                .setPositiveButton("确定", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int which) {
                        String text = edit.getText().toString().trim();
                        if (!text.isEmpty()) onSubmit.onSubmit(text);
                    }
                })
                .setNegativeButton("取消", null)
                .create();
        dialog.setOnShowListener(new DialogInterface.OnShowListener() {
            @Override public void onShow(DialogInterface d) {
                edit.requestFocus();
                dialog.getWindow().setSoftInputMode(
                        WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_VISIBLE);
                InputMethodManager imm = (InputMethodManager)
                        ctx.getSystemService(Context.INPUT_METHOD_SERVICE);
                if (imm != null) imm.showSoftInput(edit, InputMethodManager.SHOW_IMPLICIT);
            }
        });
        dialog.show();
    }

    private SystemInputDialog() {}
}
