package ee.schimke.composeai.rcplayer.compose

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotFocused
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.runSkikoComposeUiTest
import androidx.compose.ui.unit.Density
import ee.schimke.composeai.rcplayer.protocol.RcDimensionType
import ee.schimke.composeai.rcplayer.protocol.RcDocument
import ee.schimke.composeai.rcplayer.protocol.RcFloatWord
import ee.schimke.composeai.rcplayer.protocol.RcHeader
import ee.schimke.composeai.rcplayer.protocol.RcHeightModifier
import ee.schimke.composeai.rcplayer.protocol.RcLayoutContent
import ee.schimke.composeai.rcplayer.protocol.RcNamedVariable
import ee.schimke.composeai.rcplayer.protocol.RcNoArg
import ee.schimke.composeai.rcplayer.protocol.RcOpcodes
import ee.schimke.composeai.rcplayer.protocol.RcOperation
import ee.schimke.composeai.rcplayer.protocol.RcRootLayout
import ee.schimke.composeai.rcplayer.protocol.RcTextData
import ee.schimke.composeai.rcplayer.protocol.RcTextInputLayout
import ee.schimke.composeai.rcplayer.protocol.RcTextLayout
import ee.schimke.composeai.rcplayer.protocol.RcVersion
import ee.schimke.composeai.rcplayer.protocol.RcWidthModifier
import ee.schimke.composeai.rcplayer.runtime.RcNamedValue
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalTestApi::class)
class RcTextInputEditingTest {
  private val reports = mutableListOf<Pair<String, String>>()
  private val host = RcTextInputHost { name, value -> reports += name to value }

  @Test
  fun withoutAHostAnInputStaysReadOnly() =
    runSkikoComposeUiTest(size = SIZE, density = Density(1f)) {
      setContent { RcComposePlayer(document(), Modifier.fillMaxSize()) }
      onAllNodes(hasSetTextAction()).assertCountEquals(0)
    }

  @Test
  fun typingUpdatesTheStringItsReadersAndTheHost() =
    runSkikoComposeUiTest(size = SIZE, density = Density(1f)) {
      play(document())
      // Reported as it appears, so a host knows a value nobody typed.
      runOnIdle { assertEquals(listOf("input:name" to ""), reports) }
      onNodeWithText("hint").assertExists()
      onNode(hasSetTextAction()).performClick()
      onNode(hasSetTextAction()).performTextInput("Anouk")
      runOnIdle { assertEquals("input:name" to "Anouk", reports.last()) }
      onNodeWithText("hint").assertDoesNotExist()
      // The label bound to the same string is not a second field, and follows the value.
      onAllNodes(hasSetTextAction()).assertCountEquals(1)
      onAllNodes(hasText("Anouk")).assertCountEquals(2)
    }

  @Test
  fun aTapInTheBoxFocusesAndATouchOutsideEndsEditing() =
    runSkikoComposeUiTest(size = SIZE, density = Density(1f)) {
      play(document())
      // The box is 48 px high; its lower half is below the text.
      onRoot().performTouchInput { click(Offset(200f, 40f)) }
      onNode(hasSetTextAction()).assertIsFocused()
      onRoot().performTouchInput { click(Offset(10f, 190f)) }
      onNode(hasSetTextAction()).assertIsNotFocused()
    }

  @Test
  fun commitOnDoneWritesOnlyWhenEditingEnds() =
    runSkikoComposeUiTest(size = SIZE, density = Density(1f)) {
      play(document(inputFlags = SINGLE_LINE or COMMIT_ON_DONE))
      onNode(hasSetTextAction()).performClick()
      onNode(hasSetTextAction()).performTextInput("Utrecht")
      runOnIdle { assertEquals("input:name" to "", reports.last()) }
      onRoot().performTouchInput { click(Offset(10f, 190f)) }
      runOnIdle { assertEquals("input:name" to "Utrecht", reports.last()) }
      onNode(hasSetTextAction()).assertTextEquals("Utrecht")
    }

  @Test
  fun aHostWriteShowsInTheFieldAndSurvivesTheEndOfEditing() =
    runSkikoComposeUiTest(size = SIZE, density = Density(1f)) {
      val values = mutableStateMapOf<String, RcNamedValue>()
      val document = document()
      setContent {
        CompositionLocalProvider(LocalRcTextInputHost provides host) {
          RcComposePlayer(document, Modifier.fillMaxSize(), namedValues = values)
        }
      }
      runOnIdle { values["USER:input:name"] = RcNamedValue.Text("Zosia") }
      onNode(hasSetTextAction()).assertTextEquals("Zosia")
      runOnIdle { assertEquals("input:name" to "Zosia", reports.last()) }
      // Written while the field has the focus: ending the edit does not put the old text back.
      onNode(hasSetTextAction()).performClick()
      runOnIdle { values["USER:input:name"] = RcNamedValue.Text("Ola") }
      onRoot().performTouchInput { click(Offset(10f, 190f)) }
      onNode(hasSetTextAction()).assertTextEquals("Ola")
      runOnIdle { assertEquals("input:name" to "Ola", reports.last()) }
    }

  @Test
  fun theFilterAndTheMaximumLengthApply() =
    runSkikoComposeUiTest(size = SIZE, density = Density(1f)) {
      play(document(filter = FILTER_DIGITS, maxLength = 4))
      onNode(hasSetTextAction()).performTextReplacement("10a-9 5078")
      onNode(hasSetTextAction()).assertTextEquals("1095")
    }

  private fun androidx.compose.ui.test.SkikoComposeUiTest.play(document: RcDocument) {
    setContent {
      CompositionLocalProvider(LocalRcTextInputHost provides host) {
        RcComposePlayer(document, Modifier.fillMaxSize())
      }
    }
  }

  private fun document(
    inputFlags: Int = SINGLE_LINE,
    filter: Int = 0,
    maxLength: Int = 0,
  ): RcDocument =
    RcDocument(
      RcHeader(RcVersion(1, 1, 0), legacyWidth = 300, legacyHeight = 200, properties = emptyList()),
      listOf<RcOperation>(
        RcTextData(VALUE, ""),
        RcTextData(HINT, "hint"),
        RcNamedVariable(VALUE, RcNamedVariable.STRING_TYPE, "USER:input:name"),
        RcRootLayout(1),
        RcLayoutContent(2),
        RcTextInputLayout(
          10,
          -1,
          VALUE,
          inputFlags = inputFlags,
          filter = filter,
          maxLength = maxLength,
          hintId = HINT,
        ),
        RcWidthModifier(RcDimensionType.EXACT, RcFloatWord.literal(300f)),
        RcHeightModifier(RcDimensionType.EXACT, RcFloatWord.literal(48f)),
        RcLayoutContent(11),
        label(12),
        RcNoArg(RcOpcodes.CONTAINER_END),
        RcNoArg(RcOpcodes.CONTAINER_END),
        RcNoArg(RcOpcodes.CONTAINER_END),
        label(13),
        RcNoArg(RcOpcodes.CONTAINER_END),
        RcNoArg(RcOpcodes.CONTAINER_END),
        RcNoArg(RcOpcodes.CONTAINER_END),
      ),
    )

  private fun label(componentId: Int) =
    RcTextLayout(
      componentId = componentId,
      animationId = -1,
      textId = VALUE,
      color = 0xff000000.toInt(),
      fontSize = RcFloatWord.literal(16f),
      fontStyle = 0,
      fontWeight = RcFloatWord.literal(400f),
      fontFamilyId = -1,
      textAlignAndFlags = RcTextLayout.ALIGN_LEFT,
      overflow = RcTextLayout.OVERFLOW_CLIP,
      maxLines = 1,
    )

  private companion object {
    val SIZE = Size(300f, 200f)
    const val VALUE = 58
    const val HINT = 59
    const val SINGLE_LINE = 1
    const val COMMIT_ON_DONE = 2
    const val FILTER_DIGITS = 1
  }
}
