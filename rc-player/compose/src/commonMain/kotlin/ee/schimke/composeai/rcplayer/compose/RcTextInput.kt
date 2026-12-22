package ee.schimke.composeai.rcplayer.compose

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.text.BasicSecureTextField
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.KeyboardActionHandler
import androidx.compose.foundation.text.input.TextFieldBuffer
import androidx.compose.foundation.text.input.TextFieldDecorator
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.placeCursorAtEnd
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.ProvidableCompositionLocal
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusManager
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import ee.schimke.composeai.rcplayer.protocol.RcDocument
import ee.schimke.composeai.rcplayer.protocol.RcHostNames
import ee.schimke.composeai.rcplayer.protocol.RcNamedVariable
import ee.schimke.composeai.rcplayer.protocol.RcTextInputLayout
import ee.schimke.composeai.rcplayer.runtime.RcLayoutNode
import kotlinx.coroutines.flow.drop

/**
 * Turns on editing of AndroidX `TextInputLayout`s and tells the host what was typed.
 *
 * Without one (the default) a text input is drawn as the box it extends, as AndroidX's player draws
 * it without text input support, so widgets, screenshots and conformance renders are unchanged.
 * Provide one through [LocalRcTextInputHost] to get a text field in its place.
 *
 * The player keeps a focused field above the keyboard itself. A SwiftUI host that shows the player
 * should add `.ignoresSafeArea(.keyboard)`, or the keyboard is avoided twice.
 */
@ExperimentalRcPlayerApi
public fun interface RcTextInputHost {
  /**
   * The text of the input bound to the document's string [name], given without the `USER:`
   * namespace: once when the field appears, then every time it changes. An input whose string has
   * no name can be edited but is not reported.
   *
   * To write such a string back through `namedValues`, a [name] that itself holds a colon needs the
   * namespace again, or the player reads its first part as one.
   */
  public fun onTextChanged(name: String, value: String)
}

/** The host of the text inputs below; null (the default) leaves them read-only. */
@ExperimentalRcPlayerApi
public val LocalRcTextInputHost: ProvidableCompositionLocal<RcTextInputHost?> =
  staticCompositionLocalOf {
    null
  }

/** The text inputs of one document, for a player that has a [RcTextInputHost]. */
internal class RcTextInputSession(
  document: RcDocument,
  private val host: () -> RcTextInputHost,
) {
  /** By component id: the linker keeps an input as a box under the id of its operation. */
  private val layouts: Map<Int, RcTextInputLayout> =
    document.operations.filterIsInstance<RcTextInputLayout>().associateBy { it.componentId }

  private val names: Map<Int, String> =
    document.operations
      .filterIsInstance<RcNamedVariable>()
      .filter { it.type == RcNamedVariable.STRING_TYPE }
      .associate {
        it.id to
          it.name.removePrefix(
            "${RcHostNames.USER_NAMESPACE}${RcHostNames.NAMESPACE_SEPARATOR}",
          )
      }

  private val reported = mutableMapOf<Int, String>()

  /** Set by the input a pointer went down in, read by the player's root after it. */
  var pointerInInput: Boolean = false

  fun layout(componentId: Int): RcTextInputLayout? = layouts[componentId]

  fun report(textId: Int, value: String) {
    val name = names[textId] ?: return
    if (reported.put(textId, value) != value) host().onTextChanged(name, value)
  }

  /**
   * The inputs and everything inside them. They have to be composed: the flat layout draws text
   * itself, with no composable to make a field of.
   */
  fun composedComponents(root: RcLayoutNode.Root?): Set<Int> {
    val composed = HashSet<Int>()
    fun visit(node: RcLayoutNode, inInput: Boolean) {
      val inside = inInput || (node is RcLayoutNode.Box && node.componentId in layouts)
      if (inside) composed += node.componentId
      node.layoutChildren().forEach { visit(it, inside) }
    }
    if (root != null) visit(root, false)
    return composed
  }
}

/** The input the composition is inside of. */
internal class RcTextInputScope(
  val layout: RcTextInputLayout,
  val session: RcTextInputSession,
) {
  val focusRequester = FocusRequester()
}

internal val LocalRcTextInputSession = staticCompositionLocalOf<RcTextInputSession?> { null }

internal val LocalRcTextInputScope = compositionLocalOf<RcTextInputScope?> { null }

/** A tap anywhere in the input's box, its padding included, focuses its field. */
internal fun Modifier.rcTextInputTarget(scope: RcTextInputScope): Modifier =
  pointerInput(scope) {
    awaitEachGesture {
      awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
      scope.session.pointerInInput = true
      if (waitForUpOrCancellation() != null) scope.focusRequester.requestFocus()
    }
  }

/**
 * For the player's root: a touch outside every input ends editing, as AndroidX's editor does. It
 * ends on the way down, so a field that commits on done has committed before a button's click.
 */
internal fun Modifier.rcTextInputDismiss(
  session: RcTextInputSession,
  focusManager: FocusManager,
): Modifier =
  pointerInput(session, focusManager) {
    awaitEachGesture {
      // The final pass runs after every input saw the initial one.
      awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Final)
      if (!session.pointerInInput) focusManager.clearFocus()
      session.pointerInInput = false
    }
  }

/**
 * A text field in the place of the text an input binds, matching AndroidX's `RcTextInputField`: the
 * text is written back on every change, or only when editing ends for `FLAG_COMMIT_ON_DONE`.
 */
@Composable
internal fun RcEditableText(
  scope: RcTextInputScope,
  text: String,
  hint: String?,
  style: TextStyle,
  modifier: Modifier,
  onValueChange: (String) -> Unit,
) {
  val layout = scope.layout
  val commitOnDone = layout.hasFlag(TextInputFlag.COMMIT_ON_DONE)
  val secure =
    layout.keyboardType == TextInputKeyboard.PASSWORD ||
      layout.keyboardType == TextInputKeyboard.NUMBER_PASSWORD
  // A secure field is a single line by construction.
  val singleLine = secure || layout.hasFlag(TextInputFlag.SINGLE_LINE)
  val field = remember(scope) { TextFieldState(text, TextRange(text.length)) }
  var focused by remember(scope) { mutableStateOf(false) }
  // What the document holds, so a change from outside (a host write, an action) is told apart from
  // the field's own write.
  val latestText by rememberUpdatedState(text)
  val latestOnValueChange by rememberUpdatedState(onValueChange)

  fun commit() {
    val value = field.text.toString()
    if (value != latestText) latestOnValueChange(value)
  }

  LaunchedEffect(scope, text) { scope.session.report(layout.textId, text) }
  // Follows the string while nobody is typing, and catches up when editing ends.
  LaunchedEffect(scope, text, focused) {
    if (!focused && field.text.toString() != text) field.setTextAndPlaceCursorAtEnd(text)
  }
  if (!commitOnDone) {
    LaunchedEffect(field) {
      snapshotFlow { field.text.toString() }.drop(1).collect { latestOnValueChange(it) }
    }
  }

  val transformation = remember(layout, singleLine) { RcInputTransformation(layout, singleLine) }
  val fieldModifier =
    modifier.focusRequester(scope.focusRequester).onFocusChanged { focus ->
      val wasFocused = focused
      focused = focus.isFocused
      if (wasFocused && !focus.isFocused && commitOnDone) commit()
    }
  val onKeyboardAction = KeyboardActionHandler { performDefault ->
    if (commitOnDone) commit()
    // Next and Previous move the focus; Done and the rest hide the keyboard.
    performDefault()
  }
  val decorator = TextFieldDecorator { inner ->
    if (field.text.isEmpty() && !hint.isNullOrEmpty()) {
      BasicText(
        text = hint,
        style = style.copy(color = style.color.copy(alpha = HINT_ALPHA)),
        maxLines = 1,
      )
    }
    inner()
  }
  if (secure) {
    BasicSecureTextField(
      state = field,
      modifier = fieldModifier,
      inputTransformation = transformation,
      textStyle = style,
      keyboardOptions = layout.keyboardOptions(),
      onKeyboardAction = onKeyboardAction,
      cursorBrush = SolidColor(style.color),
      decorator = decorator,
    )
  } else {
    BasicTextField(
      state = field,
      modifier = fieldModifier,
      inputTransformation = transformation,
      textStyle = style,
      keyboardOptions = layout.keyboardOptions(),
      onKeyboardAction = onKeyboardAction,
      lineLimits =
        if (singleLine) TextFieldLineLimits.SingleLine else TextFieldLineLimits.MultiLine(),
      cursorBrush = SolidColor(style.color),
      decorator = decorator,
    )
  }
}

private const val HINT_ALPHA = 0.4f

/** AndroidX `TextInputLayout.KEYBOARD_*`. */
private object TextInputKeyboard {
  const val UNSPECIFIED = 0
  const val TEXT = 1
  const val ASCII = 2
  const val NUMBER = 3
  const val PHONE = 4
  const val URI = 5
  const val EMAIL = 6
  const val PASSWORD = 7
  const val NUMBER_PASSWORD = 8
  const val DECIMAL = 9
}

/** AndroidX `TextInputLayout.IME_ACTION_*`. */
private object TextInputImeAction {
  const val NONE = 0
  const val DEFAULT = 1
  const val GO = 2
  const val SEARCH = 3
  const val SEND = 4
  const val PREVIOUS = 5
  const val NEXT = 6
  const val DONE = 7
}

/** AndroidX `TextInputLayout.FLAG_*` bits of `inputFlags`. */
private object TextInputFlag {
  const val SINGLE_LINE = 1
  const val COMMIT_ON_DONE = 2
  const val AUTO_CORRECT = 4
  const val CAPITALIZE_CHARACTERS = 8
  const val CAPITALIZE_WORDS = 16
  const val CAPITALIZE_SENTENCES = 32
}

/** AndroidX `TextInputLayout.FILTER_*`. */
private object TextInputFilter {
  const val NONE = 0
  const val DIGITS = 1
  const val DECIMAL = 2
  const val ALPHANUMERIC = 3
  const val HEXADECIMAL = 4
}

private fun RcTextInputLayout.hasFlag(flag: Int): Boolean = inputFlags and flag != 0

private fun RcTextInputLayout.keyboardOptions(): KeyboardOptions =
  KeyboardOptions(
    capitalization =
      when {
        hasFlag(TextInputFlag.CAPITALIZE_CHARACTERS) -> KeyboardCapitalization.Characters
        hasFlag(TextInputFlag.CAPITALIZE_WORDS) -> KeyboardCapitalization.Words
        hasFlag(TextInputFlag.CAPITALIZE_SENTENCES) -> KeyboardCapitalization.Sentences
        else -> KeyboardCapitalization.None
      },
    autoCorrectEnabled = hasFlag(TextInputFlag.AUTO_CORRECT),
    keyboardType =
      when (keyboardType) {
        TextInputKeyboard.ASCII -> KeyboardType.Ascii
        TextInputKeyboard.NUMBER -> KeyboardType.Number
        TextInputKeyboard.PHONE -> KeyboardType.Phone
        TextInputKeyboard.URI -> KeyboardType.Uri
        TextInputKeyboard.EMAIL -> KeyboardType.Email
        TextInputKeyboard.PASSWORD -> KeyboardType.Password
        TextInputKeyboard.NUMBER_PASSWORD -> KeyboardType.NumberPassword
        TextInputKeyboard.DECIMAL -> KeyboardType.Decimal
        else -> KeyboardType.Text // UNSPECIFIED, TEXT
      },
    imeAction =
      when (imeAction) {
        TextInputImeAction.NONE -> ImeAction.None
        TextInputImeAction.GO -> ImeAction.Go
        TextInputImeAction.SEARCH -> ImeAction.Search
        TextInputImeAction.SEND -> ImeAction.Send
        TextInputImeAction.PREVIOUS -> ImeAction.Previous
        TextInputImeAction.NEXT -> ImeAction.Next
        TextInputImeAction.DONE -> ImeAction.Done
        // DEFAULT
        else -> if (hasFlag(TextInputFlag.SINGLE_LINE)) ImeAction.Done else ImeAction.Default
      },
  )

/** The character filter and maximum length of [this] applied to a candidate value. */
private fun RcTextInputLayout.filterInput(text: String): String {
  val allowed: ((Char) -> Boolean)? =
    when (filter) {
      TextInputFilter.DIGITS -> { c ->
        c in '0'..'9'
      }
      TextInputFilter.DECIMAL -> { c ->
        c in '0'..'9' || c in ".,-"
      }
      TextInputFilter.HEXADECIMAL -> { c ->
        c in '0'..'9' || c in 'a'..'f' || c in 'A'..'F'
      }
      TextInputFilter.ALPHANUMERIC -> { c ->
        c.isLetterOrDigit()
      }
      else -> null // NONE
    }
  val filtered = if (allowed != null) text.filter(allowed) else text
  return if (maxLength > 0) filtered.take(maxLength) else filtered
}

/** Filter, length and, for a single line, no line breaks from a paste. */
private class RcInputTransformation(
  private val layout: RcTextInputLayout,
  private val singleLine: Boolean,
) : InputTransformation {
  override fun TextFieldBuffer.transformInput() {
    val current = asCharSequence().toString()
    val oneLine = if (singleLine) current.replace("\n", "").replace("\r", "") else current
    val filtered = layout.filterInput(oneLine)
    if (filtered != current) {
      replace(0, length, filtered)
      placeCursorAtEnd()
    }
  }
}
