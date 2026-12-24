package codes.side.colorpicker.material3

import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import codes.side.color.ColorSpace
import codes.side.color.ColorValue
import codes.side.color.DisplayP3
import codes.side.color.Hsl
import codes.side.color.Hsv
import codes.side.color.Lab
import codes.side.color.Lch
import codes.side.color.Okhsl
import codes.side.color.Oklab
import codes.side.color.Oklch
import codes.side.color.Srgb
import codes.side.colorpicker.state.rememberColorPickerState
import kotlin.math.roundToInt
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue
import androidx.compose.ui.graphics.colorspace.ColorSpaces as ComposeSpaces

@OptIn(ExperimentalTestApi::class)
class ColorPickerDialogTest {

    private val teal = Okhsl(200.0, 0.8, 0.5)

    private val radioButton = SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.RadioButton)

    @Test
    fun onlyTheLibraryImplementsTheScope() {
        // Sealed, so a member added later breaks no app: nothing outside the library can implement it.
        assertTrue(ColorPickerDialogScope::class.java.isSealed)
    }

    @Test
    fun noSpacesAreRefused() {
        assertFailsWith<IllegalArgumentException> {
            runComposeUiTest { setContent { ColorPickerDialog(teal, onValueSelected = {}, onDismissRequest = {}, spaces = emptyList()) } }
        }
        assertFailsWith<IllegalArgumentException> {
            runComposeUiTest { setContent { ColorPickerDialog(Color.Red, onColorSelected = {}, onDismissRequest = {}, spaces = emptyList()) } }
        }
    }

    @Test
    fun aReplacedSliderReadsAndWritesTheDialogsState() = runComposeUiTest {
        // The dialog builds its own state, so its slots are the only place a caller can reach it.
        var selected: ColorValue? = null
        setContent {
            ColorPickerDialog(
                initialValue = teal,
                onValueSelected = { selected = it },
                onDismissRequest = {},
                channelSlider = { part ->
                    if (part.channel === Okhsl.H) {
                        Text("Farbton ${part.state.displayValue(part.channel).roundToInt()}")
                        TextButton(onClick = { part.state[Okhsl.H] = 120.0 }) { Text("Grün") }
                    } else {
                        ChannelSlider(part.state, part.channel)
                    }
                },
            )
        }
        onNodeWithText("Farbton 200").assertExists()
        onNodeWithText("Grün").performClick()
        onNodeWithText("Farbton 120").assertExists()
        onNodeWithText("OK").performClick()
        assertEquals(120.0, selected?.get(Okhsl.H), "confirm returns what the slot wrote")
    }

    @Test
    fun theOtherSlidersKeepWorkingBesideAReplacedOne() = runComposeUiTest {
        setContent {
            ColorPickerDialog(
                initialValue = teal,
                onValueSelected = {},
                onDismissRequest = {},
                channelSlider = { part -> if (part.channel === Okhsl.H) Text("Farbton") else ChannelSlider(part.state, part.channel) },
            )
        }
        onNodeWithText("Farbton").assertExists()
        onNodeWithText("Hue").assertDoesNotExist()
        onNodeWithText("Saturation").assertExists()
        onNodeWithText("Lightness").assertExists()
    }

    @Test
    fun theDefaultSlidersAreDrawnWhenNoSlotIsPassed() = runComposeUiTest {
        setContent { ColorPickerDialog(initialValue = teal, onValueSelected = {}, onDismissRequest = {}) }
        onNodeWithText("Hue").assertExists()
        onNodeWithText("Saturation").assertExists()
        onNodeWithText("Lightness").assertExists()
        onNodeWithText("Alpha").assertExists()
    }

    @Test
    fun dismissingReportsNothing() = runComposeUiTest {
        var selected: ColorValue? = null
        var dismissed = false
        setContent { ColorPickerDialog(initialValue = teal, onValueSelected = { selected = it }, onDismissRequest = { dismissed = true }) }
        onNodeWithText("Cancel").performClick()
        assertEquals(true, dismissed)
        assertNull(selected)
    }

    @Test
    fun anUneditedConfirmReturnsTheInitialValue() = runComposeUiTest {
        // Converted into the Okhsl shown on the way out, a Display P3 red would come back clipped to sRGB.
        val p3Red = DisplayP3(1.0, 0.0, 0.0)
        var selected: ColorValue? = null
        setContent { ColorPickerDialog(initialValue = p3Red, onValueSelected = { selected = it }, onDismissRequest = {}) }
        onNodeWithText("OK").performClick()
        assertSame(p3Red, selected)
    }

    @Test
    fun aConfirmAfterRestoringReturnsTheInitialValue() = runComposeUiTest {
        val p3Red = DisplayP3(1.0, 0.0, 0.0)
        var selected: ColorValue? = null
        setContent { ColorPickerDialog(initialValue = p3Red, onValueSelected = { selected = it }, onDismissRequest = {}) }
        sliderNamed("Hue").performSemanticsAction(SemanticsActions.SetProgress) { it(0.5f) }
        onNodeWithContentDescription("Original color").performClick()
        onNodeWithText("OK").performClick()
        assertSame(p3Red, selected)
    }

    @Test
    fun anEditReturnsTheValueInTheSpaceShown() = runComposeUiTest {
        var selected: ColorValue? = null
        setContent { ColorPickerDialog(initialValue = DisplayP3(0.2, 0.4, 0.6), onValueSelected = { selected = it }, onDismissRequest = {}) }
        sliderNamed("Lightness").performSemanticsAction(SemanticsActions.SetProgress) { it(0.5f) }
        onNodeWithText("OK").performClick()
        assertSame(Okhsl, selected?.space)
    }

    @Test
    fun anAlphaEditKeepsTheValuesOwnSpace() = runComposeUiTest {
        var selected: ColorValue? = null
        setContent { ColorPickerDialog(initialValue = DisplayP3(0.2, 0.4, 0.6), onValueSelected = { selected = it }, onDismissRequest = {}) }
        sliderNamed("Alpha").performSemanticsAction(SemanticsActions.SetProgress) { it(0.5f) }
        onNodeWithText("OK").performClick()
        assertSame(DisplayP3, selected?.space)
        assertNotEquals(1.0, selected?.alpha)
    }

    @Test
    fun switchingSpaceWithoutAnEditReturnsTheInitialValue() = runComposeUiTest {
        val p3 = DisplayP3(0.2, 0.4, 0.6)
        var selected: ColorValue? = null
        setContent { ColorPickerDialog(initialValue = p3, onValueSelected = { selected = it }, onDismissRequest = {}) }
        onNodeWithText("HSV").performClick()
        onNodeWithText("Value").assertExists()
        onNodeWithText("OK").performClick()
        assertSame(p3, selected)
    }

    @Test
    fun anEditAfterSwitchingIsReturnedInTheNewSpace() = runComposeUiTest {
        var selected: ColorValue? = null
        setContent { ColorPickerDialog(initialValue = teal, onValueSelected = { selected = it }, onDismissRequest = {}) }
        onNodeWithText("HSV").performClick()
        sliderNamed("Value").performSemanticsAction(SemanticsActions.SetProgress) { it(0.3f) }
        onNodeWithText("OK").performClick()
        assertSame(Hsv, selected?.space)
    }

    @Test
    fun itOpensInTheValuesOwnSpace() = runComposeUiTest {
        setContent { ColorPickerDialog(initialValue = Hsv(190.0, 70.0, 60.0), onValueSelected = {}, onDismissRequest = {}) }
        onNodeWithText("HSV").assertIsSelected()
        onNodeWithText("Okhsl").assertIsNotSelected()
        onNodeWithText("Value").assertExists()
    }

    @Test
    fun aNewInitialValueResetsTheDialog() = runComposeUiTest {
        var initial by mutableStateOf<ColorValue>(teal)
        var selected: ColorValue? = null
        setContent { ColorPickerDialog(initialValue = initial, onValueSelected = { selected = it }, onDismissRequest = {}) }
        sliderNamed("Hue").performSemanticsAction(SemanticsActions.SetProgress) { it(0.5f) }
        initial = Okhsl(40.0, 0.5, 0.6)
        waitForIdle()
        onNodeWithText("OK").performClick()
        assertEquals(Okhsl(40.0, 0.5, 0.6), selected)
    }

    @Test
    fun anUneditedConfirmReturnsTheInitialComposeColorExactly() = runComposeUiTest {
        // Mapped into sRGB on the way out, a Display P3 red would come back clipped to #FF0B0C.
        val p3Red = Color(1f, 0f, 0f, 1f, ComposeSpaces.DisplayP3)
        var selected: Color? = null
        setContent { ColorPickerDialog(initialColor = p3Red, onColorSelected = { selected = it }, onDismissRequest = {}) }
        onNodeWithText("OK").performClick()
        assertEquals(p3Red, selected)
    }

    @Test
    fun theColorFormReturnsAComposeColor() = runComposeUiTest {
        var selected: Color? = null
        setContent { ColorPickerDialog(initialColor = Color(0xFF3366CC), onColorSelected = { selected = it }, onDismissRequest = {}) }
        sliderNamed("Lightness").performSemanticsAction(SemanticsActions.SetProgress) { it(0.3f) }
        onNodeWithText("OK").performClick()
        assertNotEquals(Color(0xFF3366CC), selected)
        assertEquals(ComposeSpaces.Srgb, selected?.colorSpace)
    }

    @Test
    fun theColorFormOpensInTheFirstSpace() = runComposeUiTest {
        // A Compose Color is sRGB whatever the user picked it in, so its space says nothing about where they were.
        setContent { ColorPickerDialog(initialColor = Color(0xFF3366CC), onColorSelected = {}, onDismissRequest = {}) }
        onNodeWithText("Okhsl").assertIsSelected()
    }

    @Test
    fun aDialogCanLeaveOutAlphaAndThePlane() = runComposeUiTest {
        setContent { ColorPickerDialog(initialValue = teal, onValueSelected = {}, onDismissRequest = {}, plane = null, alphaSlider = null) }
        onNodeWithText("Hue").assertExists()
        onNodeWithText("Alpha").assertDoesNotExist()
        onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsActions.CustomActions)).assertCountEquals(0)
    }

    // Too narrow to go side by side. In a window too short to stack in, its body scrolls.
    @Composable
    private fun NarrowDialog() {
        ColorPickerDialog(
            initialValue = teal,
            onValueSelected = {},
            onDismissRequest = {},
            modifier = Modifier.width(420.dp),
            properties = DialogProperties(usePlatformDefaultWidth = false),
        )
    }

    @Test
    fun aDialogInAShortWindowScrollsFromBelowItsPlane() = runDesktopComposeUiTest(width = 780, height = 280) {
        // The plane keeps every touch on it, so one as tall as the body would leave no swipe that reaches the sliders.
        setContent { NarrowDialog() }
        val body = onNode(SemanticsMatcher.keyIsDefined(SemanticsProperties.VerticalScrollAxisRange))
        val plane = onNode(SemanticsMatcher.keyIsDefined(SemanticsActions.CustomActions))
        fun scrolled() = body.fetchSemanticsNode().config[SemanticsProperties.VerticalScrollAxisRange].value()

        val above = plane.getUnclippedBoundsInRoot().top - body.getUnclippedBoundsInRoot().top
        body.performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, with(density) { above.toPx() }) }
        waitForIdle()
        val planeAtTheTop = scrolled()

        body.performTouchInput { swipeUp(startY = bottom - 4.dp.toPx(), endY = top) }
        waitForIdle()
        assertTrue(scrolled() > planeAtTheTop, "the body stayed at $planeAtTheTop")
    }

    @Test
    fun aDialogsPlaneIsAtMostThreeFifthsOfItsBody() = runDesktopComposeUiTest(width = 780, height = 360) {
        setContent { NarrowDialog() }
        val body = onNode(SemanticsMatcher.keyIsDefined(SemanticsProperties.VerticalScrollAxisRange)).getUnclippedBoundsInRoot()
        val plane = onNode(SemanticsMatcher.keyIsDefined(SemanticsActions.CustomActions)).getUnclippedBoundsInRoot()
        assertEquals((body.bottom - body.top).value * 0.6f, (plane.bottom - plane.top).value, 0.5f)
    }

    @Test
    fun aDialogOnAnUprightPhoneKeepsItsPlanesProportion() = runDesktopComposeUiTest(width = 360, height = 640) {
        setContent { ColorPickerDialog(initialValue = teal, onValueSelected = {}, onDismissRequest = {}) }
        val plane = onNode(SemanticsMatcher.keyIsDefined(SemanticsActions.CustomActions)).getUnclippedBoundsInRoot()
        assertEquals((plane.right - plane.left).value / 1.6f, (plane.bottom - plane.top).value, 0.5f)
    }

    @Test
    fun oneSpaceShowsNoSwitcher() = runComposeUiTest {
        setContent { ColorPickerDialog(initialValue = teal, onValueSelected = {}, onDismissRequest = {}, spaces = listOf(Okhsl)) }
        onAllNodes(radioButton).assertCountEquals(0)
        onNodeWithText("Okhsl").assertDoesNotExist()
    }

    @Test
    fun threeSpacesAreARowOfRadioButtons() = runComposeUiTest {
        setContent { ColorPickerDialog(initialValue = teal, onValueSelected = {}, onDismissRequest = {}, spaces = listOf(Okhsl, Hsl, Srgb)) }
        onAllNodes(radioButton).assertCountEquals(3)
        onNodeWithText("Okhsl").assertIsSelected()
        onNodeWithText("HSL").performClick()
        onNodeWithText("HSL").assertIsSelected()
        onNodeWithText("Okhsl").assertIsNotSelected()
    }

    @Test
    fun sevenSpacesAreAMenu() = runComposeUiTest {
        val spaces = listOf<ColorSpace>(Okhsl, Oklch, Oklab, Hsv, Hsl, Lab, Lch)
        setContent { ColorPickerDialog(initialValue = teal, onValueSelected = {}, onDismissRequest = {}, spaces = spaces) }
        onAllNodes(radioButton).assertCountEquals(0)
        onNodeWithText("Okhsl").performClick()
        onNodeWithText("LCH").performClick()
        onNodeWithText("LCH").assertExists()
        onNodeWithText("Chroma").assertExists()
        onNodeWithText("Okhsl").assertDoesNotExist()
    }

    @Test
    fun theMenuIsAListOfRadioButtons() = runComposeUiTest {
        val spaces = listOf<ColorSpace>(Okhsl, Oklch, Oklab, Hsv, Hsl, Lab, Lch)
        setContent { ColorPickerDialog(initialValue = teal, onValueSelected = {}, onDismissRequest = {}, spaces = spaces) }
        onNodeWithText("Okhsl")
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.DropdownList))
            .performClick()
        onAllNodes(radioButton).assertCountEquals(7)
        onNode(radioButton and hasText("Okhsl")).assertIsSelected()
        onNode(radioButton and hasText("LCH")).assertIsNotSelected()
        onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.SelectableGroup)).assertCountEquals(1)
    }

    @Test
    fun aDisabledMenuDoesNotOpen() = runComposeUiTest {
        val spaces = listOf<ColorSpace>(Okhsl, Oklch, Oklab, Hsv, Hsl, Lab, Lch)
        setContent { ColorPickerDialog(initialValue = teal, onValueSelected = {}, onDismissRequest = {}, spaces = spaces, enabled = false) }
        onNodeWithText("Okhsl").assertIsNotEnabled().performClick()
        onAllNodes(radioButton).assertCountEquals(0)
    }

    @Test
    fun theDialogIsAnnouncedByItsTitle() = runComposeUiTest {
        setContent { ColorPickerDialog(initialValue = teal, onValueSelected = {}, onDismissRequest = {}) }
        onNode(SemanticsMatcher.expectValue(SemanticsProperties.PaneTitle, "Select color")).assertExists()
        onAllNodes(SemanticsMatcher.expectValue(SemanticsProperties.PaneTitle, "Dialog")).assertCountEquals(0)
    }

    @Test
    fun aReplacedTitleLeavesTheDialogsName() = runComposeUiTest {
        setContent { ColorPickerDialog(initialValue = teal, onValueSelected = {}, onDismissRequest = {}, title = { Text("Brand color") }) }
        onNode(SemanticsMatcher.expectValue(SemanticsProperties.PaneTitle, "Select color")).assertExists()
    }

    @Test
    fun aPaneTitleInTheModifierRenamesTheDialog() = runComposeUiTest {
        setContent {
            ColorPickerDialog(
                initialValue = teal,
                onValueSelected = {},
                onDismissRequest = {},
                modifier = Modifier.semantics { paneTitle = "Brand color" },
                title = { Text("Brand color") },
            )
        }
        onNode(SemanticsMatcher.expectValue(SemanticsProperties.PaneTitle, "Brand color")).assertExists()
        onAllNodes(SemanticsMatcher.expectValue(SemanticsProperties.PaneTitle, "Select color")).assertCountEquals(0)
    }

    @Test
    fun theHeaderShowsTheColorInHex() = runComposeUiTest {
        setContent { ColorPickerDialog(initialValue = Srgb(0x33 / 255.0, 0x66 / 255.0, 0x99 / 255.0), onValueSelected = {}, onDismissRequest = {}) }
        onNodeWithText("#336699").assertExists()
        sliderNamed("Alpha").performSemanticsAction(SemanticsActions.SetProgress) { it(0.5f) }
        onNode(SemanticsMatcher("a hex with alpha") { node -> node.config.getOrNull(SemanticsProperties.Text).orEmpty().any { Regex("#336699[0-9A-F]{2}").matches(it.text) } })
            .assertExists()
    }

    @Test
    fun theRestoreIsEnabledOnlyOnceTheColorIsEdited() = runComposeUiTest {
        setContent { ColorPickerDialog(initialValue = teal, onValueSelected = {}, onDismissRequest = {}) }
        onNodeWithContentDescription("Original color")
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button))
            .assertIsNotEnabled()
        sliderNamed("Hue").performSemanticsAction(SemanticsActions.SetProgress) { it(0.5f) }
        onNodeWithContentDescription("Original color").assertIsEnabled()
    }

    @Test
    fun aHeaderToldItIsDisabledRestoresNothing() = runComposeUiTest {
        var selected: ColorValue? = null
        setContent {
            ColorPickerDialog(
                initialValue = teal,
                onValueSelected = { selected = it },
                onDismissRequest = {},
                header = { ColorPickerDialogDefaults.Header(dialogState, enabled = false) },
            )
        }
        sliderNamed("Hue").performSemanticsAction(SemanticsActions.SetProgress) { it(0.5f) }
        onNodeWithContentDescription("Original color").assertIsNotEnabled().performClick()
        onNodeWithText("OK").performClick()
        assertNotEquals(teal, selected)
    }

    @Test
    fun aDisabledDialogStillCloses() = runComposeUiTest {
        var selected: ColorValue? = null
        setContent { ColorPickerDialog(initialValue = teal, onValueSelected = { selected = it }, onDismissRequest = {}, enabled = false) }
        sliderNamed("Hue").assertIsNotEnabled()
        onNodeWithText("HSV").assertIsNotEnabled()
        onNodeWithText("OK").assertIsEnabled().performClick()
        assertSame(teal, selected)
    }

    @Test
    fun aSlotConfirmsThroughTheScope() = runComposeUiTest {
        var selected: ColorValue? = null
        setContent {
            // A caller that opens the dialog from a picker holds a state of its own, and whatever it is called must not
            // hide the scope's member from the slot.
            val state = rememberColorPickerState(teal)
            ColorPickerDialog(
                initialValue = state.value,
                onValueSelected = { selected = it },
                onDismissRequest = {},
                confirmButton = { TextButton(onClick = { confirm() }, enabled = dialogState.isModified) { Text("Apply") } },
            )
        }
        onNodeWithText("Apply").assertIsNotEnabled()
        sliderNamed("Hue").performSemanticsAction(SemanticsActions.SetProgress) { it(0.5f) }
        onNodeWithText("Apply").assertIsEnabled().performClick()
        assertNotEquals(teal, selected)
    }

    @Test
    fun aReplacedSlotInheritsTheDialogsTheme() = runComposeUiTest {
        setContent {
            ColorPickerDialog(
                initialValue = teal,
                onValueSelected = {},
                onDismissRequest = {},
                colors = ColorPickerDefaults.colors(checkerboardLight = Color.Red),
                header = { Text(if (ColorPickerDefaults.currentColors().checkerboardLight == Color.Red) "themed" else "unthemed") },
            )
        }
        onNodeWithText("themed").assertExists()
    }

    @Test
    fun aSlotLeftOutIsNotDrawn() = runComposeUiTest {
        setContent {
            ColorPickerDialog(initialValue = teal, onValueSelected = {}, onDismissRequest = {}, title = null, header = null, spaceSwitcher = null, dismissButton = null)
        }
        onNodeWithText("Select color").assertDoesNotExist()
        onNodeWithContentDescription("Original color").assertDoesNotExist()
        onAllNodes(radioButton).assertCountEquals(0)
        onNodeWithText("Cancel").assertDoesNotExist()
        onNodeWithText("OK").assertExists()
    }
}
