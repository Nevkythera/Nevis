package com.Nevkythera.OnyxUIEnhance.Nevis.ui.widget

import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.theme.AppUiStyle
import com.Nevkythera.OnyxUIEnhance.Nevis.ui.theme.LocalAppUiStyle
import io.github.suqi8.coui.kmp.basic.TextField
import io.github.suqi8.coui.kmp.basic.TextFieldDefaults
import io.github.suqi8.coui.kmp.basic.TextFieldMode
import io.github.suqi8.coui.kmp.layout.InputDialogDefaults

/**
 * 对话框内输入框 —— 按主题分流到两套**官方**控件。
 *
 * ## COUI（官方 TextField）
 *
 * 用 COUI 官方 [TextField]（`TextFieldMode.Line`，浮动标签 + 清除按钮 + 官方色板），
 * 视觉与 ColorOS 17 原生输入框一致。关键点：使用 `TextFieldValue` 重载并自持 selection，
 * 避免 String 版在父层受控 `value` 变化时把光标重置到 0（照 CSE `CouiInputDialog` 修法）。
 * 首次组合自动请求焦点。
 *
 * ★ 左右边距：COUI 官方 `InputDialogLayout` 给输入框加了
 *   `padding(horizontal = InputDialogDefaults.FieldMarginHorizontal)`（24dp）——因为官方
 *   `OverlayDialog` 的 customContent 槽位刻意不带左右 padding（让按钮栏撑满面板），输入框
 *   必须自带边距。本控件走的是 `NevisDialog` → `OverlayDialog` 的 customContent 槽位，
 *   同样要补这段边距，否则输入框贴着面板左右边缘（用户报「输入框没有左右边距」）。
 *
 * ## M3E（Material 3）
 *
 * 标准 [OutlinedTextField]，保持改造前视觉。
 *
 * `label` 传纯文本（COUI 的 [TextField] 用 String label，M3E 包装成 `Text`）。
 */
@Composable
fun NevisDialogTextField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    keyboardType: KeyboardType,
    modifier: Modifier = Modifier,
) {
    if (LocalAppUiStyle.current == AppUiStyle.COUI) {
        CouiDialogTextField(
            value = value,
            onValueChange = onValueChange,
            label = label,
            keyboardType = keyboardType,
            modifier = modifier,
        )
    } else {
        OutlinedTextField(
            value = value,
            onValueChange = onValueChange,
            modifier = modifier,
            singleLine = true,
            label = { Text(label) },
            keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
        )
    }
}

/** COUI 官方输入框：TextFieldValue 重载保留 selection，避免受控 text 变化时光标跳到 0。 */
@Composable
private fun CouiDialogTextField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    keyboardType: KeyboardType,
    modifier: Modifier,
) {
    val focusRequester = remember { FocusRequester() }
    LaunchedEffect(focusRequester) {
        runCatching { focusRequester.requestFocus() }
    }
    var fieldValue by remember {
        mutableStateOf(TextFieldValue(text = value, selection = TextRange(value.length)))
    }
    LaunchedEffect(value) {
        if (fieldValue.text != value) {
            fieldValue = TextFieldValue(text = value, selection = TextRange(value.length))
        }
    }
    TextField(
        value = fieldValue,
        onValueChange = { new ->
            fieldValue = new
            if (new.text != value) onValueChange(new.text)
        },
        // ★ 对齐官方 InputDialogLayout：customContent 槽位无左右 padding，输入框自带 24dp
        //   水平边距（调用方已传 fillMaxWidth + top padding，这里只补左右）。
        modifier = modifier
            .padding(horizontal = InputDialogDefaults.FieldMarginHorizontal)
            .focusRequester(focusRequester),
        backgroundMode = TextFieldMode.Line,
        colors = TextFieldDefaults.textFieldColors(),
        label = label,
        showClearButton = true,
        keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
        singleLine = true,
    )
}
