package com.astroptis.bilitv.ui.input;

import android.app.Dialog;
import android.content.Context;
import android.graphics.Color;
import android.os.Bundle;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.inputmethod.InputMethodManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;
import androidx.fragment.app.DialogFragment;

/**
 * 遥控器输入：可编辑 EditText + 屏幕按键网格。
 * 有系统输入法时可点「系统输入法」调起；无输入法的盒子上用网格输入 ASCII。
 */
public class RemoteInputDialog extends DialogFragment {
    public interface OnSubmit { void onSubmit(String text); }

    private static final String ARG_TITLE = "title";
    private static final String ARG_INITIAL = "initial";

    private static OnSubmit pending;
    private EditText edit;

    public static RemoteInputDialog newInstance(String title, String initial, OnSubmit onSubmit) {
        pending = onSubmit;
        RemoteInputDialog d = new RemoteInputDialog();
        Bundle b = new Bundle();
        b.putString(ARG_TITLE, title);
        b.putString(ARG_INITIAL, initial);
        d.setArguments(b);
        return d;
    }

    @Override public Dialog onCreateDialog(Bundle savedInstanceState) {
        Context ctx = requireContext();
        LinearLayout root = new LinearLayout(ctx);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(0xFF111111);
        root.setPadding(32, 24, 32, 24);

        TextView title = new TextView(ctx);
        title.setText(getArguments() == null ? "" : getArguments().getString(ARG_TITLE, "输入"));
        title.setTextColor(Color.WHITE);
        title.setTextSize(20);
        root.addView(title);

        edit = new EditText(ctx);
        edit.setSingleLine(false);
        edit.setText(getArguments() == null ? "" : getArguments().getString(ARG_INITIAL, ""));
        edit.setSelection(edit.getText().length());
        edit.setTextColor(Color.WHITE);
        edit.setTextSize(20);
        edit.setInputType(InputType.TYPE_CLASS_TEXT);
        edit.setBackgroundColor(0xFF222222);
        edit.setPadding(16, 12, 16, 12);
        root.addView(edit, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        addKeyRow(root, new String[]{"1","2","3","4","5","6","7","8","9","0"});
        addKeyRow(root, new String[]{"q","w","e","r","t","y","u","i","o","p"});
        addKeyRow(root, new String[]{"a","s","d","f","g","h","j","k","l",";"});
        addKeyRow(root, new String[]{"z","x","c","v","b","n","m",",",".","?"});

        LinearLayout actions = new LinearLayout(ctx);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        actions.addView(actionButton(ctx, "退格", new View.OnClickListener() {
            @Override public void onClick(View v) { backspace(); }
        }));
        actions.addView(actionButton(ctx, "空格", new View.OnClickListener() {
            @Override public void onClick(View v) { append(" "); }
        }));
        actions.addView(actionButton(ctx, "清空", new View.OnClickListener() {
            @Override public void onClick(View v) { edit.setText(""); }
        }));
        actions.addView(actionButton(ctx, "系统输入法", new View.OnClickListener() {
            @Override public void onClick(View v) { showSystemIme(); }
        }));
        actions.addView(actionButton(ctx, "取消", new View.OnClickListener() {
            @Override public void onClick(View v) { dismiss(); }
        }));
        actions.addView(actionButton(ctx, "确定", new View.OnClickListener() {
            @Override public void onClick(View v) { submit(); }
        }));
        root.addView(actions);

        Dialog d = new Dialog(ctx);
        d.requestWindowFeature(Window.FEATURE_NO_TITLE);
        d.setContentView(root);
        d.setCanceledOnTouchOutside(false);
        return d;
    }

    private void addKeyRow(LinearLayout root, String[] keys) {
        LinearLayout row = new LinearLayout(requireContext());
        row.setOrientation(LinearLayout.HORIZONTAL);
        for (final String k : keys) {
            row.addView(actionButton(requireContext(), k, new View.OnClickListener() {
                @Override public void onClick(View v) { append(k); }
            }));
        }
        root.addView(row);
    }

    private Button actionButton(Context ctx, String text, View.OnClickListener l) {
        Button b = new Button(ctx);
        b.setText(text);
        b.setTextSize(16);
        b.setTextColor(Color.WHITE);
        b.setBackgroundColor(0xFF333333);
        b.setFocusable(true);
        b.setFocusableInTouchMode(true);
        b.setOnClickListener(l);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        b.setLayoutParams(lp);
        b.setPadding(2, 4, 2, 4);
        b.setGravity(Gravity.CENTER);
        return b;
    }

    private void append(String s) {
        int start = Math.max(0, edit.getSelectionStart());
        edit.getText().insert(start, s);
    }

    private void backspace() {
        int start = edit.getSelectionStart();
        int end = edit.getSelectionEnd();
        if (start != end) {
            edit.getText().delete(Math.min(start, end), Math.max(start, end));
        } else if (start > 0) {
            edit.getText().delete(start - 1, start);
        }
    }

    private void showSystemIme() {
        InputMethodManager imm = (InputMethodManager)
                requireContext().getSystemService(Context.INPUT_METHOD_SERVICE);
        if (imm == null) return;
        edit.requestFocus();
        if (!imm.showSoftInput(edit, InputMethodManager.SHOW_IMPLICIT)) {
            Toast.makeText(requireContext(), "系统输入法不可用，请用屏幕按键",
                    Toast.LENGTH_SHORT).show();
        }
    }

    private void submit() {
        String text = edit.getText().toString().trim();
        if (pending != null) pending.onSubmit(text);
        pending = null;
        dismiss();
    }

    @Override public void onDestroyView() {
        pending = null;
        super.onDestroyView();
    }
}
