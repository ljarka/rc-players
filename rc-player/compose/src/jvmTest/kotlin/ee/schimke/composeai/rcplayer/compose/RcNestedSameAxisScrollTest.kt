package ee.schimke.composeai.rcplayer.compose

import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.runSkikoComposeUiTest
import androidx.compose.ui.unit.Density
import ee.schimke.composeai.rcplayer.protocol.RcBackgroundModifier
import ee.schimke.composeai.rcplayer.protocol.RcCanvasLayout
import ee.schimke.composeai.rcplayer.protocol.RcColumnLayout
import ee.schimke.composeai.rcplayer.protocol.RcDimensionType
import ee.schimke.composeai.rcplayer.protocol.RcDocument
import ee.schimke.composeai.rcplayer.protocol.RcFloatWord
import ee.schimke.composeai.rcplayer.protocol.RcHeader
import ee.schimke.composeai.rcplayer.protocol.RcHeightModifier
import ee.schimke.composeai.rcplayer.protocol.RcLayoutContent
import ee.schimke.composeai.rcplayer.protocol.RcNoArg
import ee.schimke.composeai.rcplayer.protocol.RcOpcodes
import ee.schimke.composeai.rcplayer.protocol.RcOperation
import ee.schimke.composeai.rcplayer.protocol.RcRootLayout
import ee.schimke.composeai.rcplayer.protocol.RcRowLayout
import ee.schimke.composeai.rcplayer.protocol.RcScrollModifier
import ee.schimke.composeai.rcplayer.protocol.RcVersion
import ee.schimke.composeai.rcplayer.protocol.RcWidthModifier
import ee.schimke.composeai.rcplayer.runtime.RcPlayerState
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * A scroll inside a same-axis scroll, which AndroidX's player lays out (a `ColumnLayout` measures
 * its children over the scroll's own dimension): a screen whose root scrolls vertically and holds a
 * column that scrolls vertically too. Compose's `verticalScroll` throws when the outer scroll
 * measures the inner one with an unbounded height; the inner scroll wraps its content instead and
 * the outer one scrolls all of it.
 */
@OptIn(ExperimentalTestApi::class)
class RcNestedSameAxisScrollTest {
  @Test
  fun aVerticalScrollInsideAVerticalScrollWrapsItsContent() {
    val state = play(document(RcScrollModifier.VERTICAL))

    assertEquals((CHILDREN * CHILD_PX - VIEWPORT_PX).toFloat(), state.float(OUTER + MAXIMUM))
    assertEquals(0f, state.float(INNER + MAXIMUM))
  }

  @Test
  fun aHorizontalScrollInsideAHorizontalScrollWrapsItsContent() {
    val state = play(document(RcScrollModifier.HORIZONTAL))

    assertEquals((CHILDREN * CHILD_PX - VIEWPORT_PX).toFloat(), state.float(OUTER + MAXIMUM))
    assertEquals(0f, state.float(INNER + MAXIMUM))
  }

  private fun play(document: RcDocument): RcPlayerState {
    var playerState: RcPlayerState? = null
    runSkikoComposeUiTest(
      size = Size(VIEWPORT_PX.toFloat(), VIEWPORT_PX.toFloat()),
      density = Density(1f),
    ) {
      setContent {
        RcComposePlayerResolved(
          prepared = remember { RcPreparedDocument(document) },
          modifier = Modifier,
          theme = RcPlayerTheme.System.resolve(),
          namedValues = rememberRcNamedValues(),
          onEvent = {},
          typefaces = RcTypefaceLoader.Default,
          systemColors = { null },
          customComponents = RcCustomComponentRegistry.Empty,
          onStateChanged = { playerState = it },
        )
      }
      waitForIdle()
    }
    return checkNotNull(playerState) { "the player never reported its state" }
  }

  /** A root scroll over a scroll of [CHILDREN] squares, both along [direction]. */
  private fun document(direction: Int): RcDocument {
    val vertical = direction == RcScrollModifier.VERTICAL
    val end = RcNoArg(RcOpcodes.CONTAINER_END)
    fun container(id: Int): RcOperation =
      if (vertical) RcColumnLayout(id, -1, 1, 1, RcFloatWord.literal(0f))
      else RcRowLayout(id, -1, 1, 1, RcFloatWord.literal(0f))
    fun scroll(base: Int): List<RcOperation> =
      listOf(
        RcScrollModifier(
          direction,
          reference(base + POSITION),
          reference(base + MAXIMUM),
          reference(base + CONTENT_LENGTH),
        ),
        // Closes the scroll modifier, which links its children like a container.
        end,
      )
    val fill = RcFloatWord.literal(1f)
    val children =
      (0 until CHILDREN).flatMap { index ->
        listOf(
          RcCanvasLayout(CHILD_IDS + index, -1),
          RcWidthModifier(RcDimensionType.EXACT, RcFloatWord.literal(CHILD_PX.toFloat())),
          RcHeightModifier(RcDimensionType.EXACT, RcFloatWord.literal(CHILD_PX.toFloat())),
          RcBackgroundModifier(
            flags = 0,
            colorId = 0,
            reserved1 = 0,
            reserved2 = 0,
            red = RcFloatWord.literal(index / CHILDREN.toFloat()),
            green = RcFloatWord.literal(0f),
            blue = RcFloatWord.literal(1f),
            alpha = RcFloatWord.literal(1f),
            shapeType = RcBackgroundModifier.SHAPE_RECTANGLE,
          ),
          end,
        )
      }
    // The inner container fills the cross axis and wraps its own, as compose-cast's screens do.
    val innerCross =
      if (vertical) RcWidthModifier(RcDimensionType.FILL, fill)
      else RcHeightModifier(RcDimensionType.FILL, fill)
    return RcDocument(
      RcHeader(
        RcVersion(1, 0, 0),
        legacyWidth = VIEWPORT_PX,
        legacyHeight = VIEWPORT_PX,
        modern = false,
      ),
      listOf(
        RcRootLayout(1),
        RcLayoutContent(2),
        container(OUTER),
        RcWidthModifier(RcDimensionType.FILL, fill),
        RcHeightModifier(RcDimensionType.FILL, fill),
      ) +
        scroll(OUTER) +
        listOf(RcLayoutContent(OUTER + 1), container(INNER), innerCross) +
        scroll(INNER) +
        listOf(RcLayoutContent(INNER + 1)) +
        children +
        // Inner content and container, outer content and container, root content and root.
        listOf(end, end, end, end, end, end),
    )
  }

  private fun reference(id: Int) = RcFloatWord(NAN_REFERENCE or id)

  private companion object {
    const val NAN_REFERENCE = 0x7fc00000
    const val VIEWPORT_PX = 400
    const val CHILD_PX = 100
    const val CHILDREN = 10
    const val OUTER = 100
    const val INNER = 200
    const val CHILD_IDS = 300
    const val POSITION = 10
    const val MAXIMUM = 11
    const val CONTENT_LENGTH = 12
  }
}
