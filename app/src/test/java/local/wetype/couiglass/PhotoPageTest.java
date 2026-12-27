/* SPDX-License-Identifier: MPL-2.0 */
package local.wetype.couiglass;

import org.junit.Test;

import static org.junit.Assert.*;

public class PhotoPageTest {
    private static final String HOST = "com.tencent.wetype.plugin.hld.";

    @Test public void onlyKnownPagesMayShowAPhoto() {
        assertEquals(PhotoPage.KEYBOARD, PhotoPage.forPanel(null));
        assertEquals(PhotoPage.CLIPBOARD, PhotoPage.forPanel(HOST + "keyboard.S15CustomPhraseAndClipboardKeyboard"));
        for (String other : new String[]{"keyboard.S29ClipboardCleanRecordKeyboard", "keyboard.S25PrivacySettingKeyboard",
                "keyboard.S24NetworkSettingKeyboard", "keyboard.S33ImagePreviewKeyboard", "keyboard.S37ProductActivityKeyboard",
                "keyboard.S100DebugKeyboard", "voice.ImeVoiceView", "keyboard.selfdraw.S11EmojiKeyboardExtra"}) {
            assertEquals(PhotoPage.HIDDEN, PhotoPage.forPanel(HOST + other));
        }
        assertEquals(PhotoPage.HIDDEN, PhotoPage.forPanel("other.keyboard.S30KeyboardChooseKeyboard"));
    }

    @Test public void voiceGuideAndRecordingNoticeUseDifferentSurfaces() {
        var guide = PhotoPage.forPanel(HOST + "view.settingkeyboard.S10SettingOfflineVoiceGuideView");
        var notice = PhotoPage.forPanel(HOST + "keyboard.S21RecordPermissionKeyboard");
        assertEquals(PhotoPage.INLINE_GUIDE, guide);
        assertTrue(guide.sharesKeyboard);
        assertEquals(PhotoPage.INFO, notice);
        assertFalse(notice.sharesKeyboard);
        assertArrayEquals(new int[]{0x7f0900a8, 0x7f090167, 0x7f0903d8, 0x7f090125}, guide.covers);
        assertEquals(0, notice.covers.length);
        for (boolean dark : new boolean[]{false, true}) {
            assertEquals(guide.tint(dark), notice.tint(dark));
            assertTrue((notice.tint(dark) >>> 24) > (PhotoPage.EMOJI.tint(dark) >>> 24));
            assertTrue((notice.tint(dark) >>> 24) < 255);
        }
    }

    @Test public void allInlineToolRoutesHavePhotoSupport() {
        assertEquals(PhotoPage.INLINE_CHOICE, PhotoPage.forPanel(PageMotion.inlinePanel(1)));
        assertEquals(PhotoPage.INLINE_GUIDE, PhotoPage.forPanel(PageMotion.inlinePanel(3)));
        assertEquals(PhotoPage.TOOLBAR_EDITOR, PhotoPage.forPanel(PageMotion.inlinePanel(4)));
        assertEquals(PhotoPage.INLINE_CHOICE, PhotoPage.forPanel(PageMotion.inlinePanel(5)));
        assertEquals(PhotoPage.INLINE_GUIDE, PhotoPage.forPanel(PageMotion.inlinePanel(7)));
        assertArrayEquals(new int[]{0x7f0901a8, 0x7f0901a9, 0x7f0901ac}, PhotoPage.TOOLBAR_EDITOR.covers);
    }

    @Test public void toolPanelsKeepSharedAndOwnHeadersSeparate() {
        String k = HOST + "keyboard.";
        for (String suffix : new String[]{"selfdraw.S27HandwriteT9Keyboard", "selfdraw.S28HandwriteT26Keyboard",
                "S20CorrectionKeyboard", "S19RecommendKeyboard", "S36GameKeyboard"}) {
            assertTrue(suffix, PhotoPage.forPanel(k + suffix).sharesKeyboard);
        }
        for (String suffix : new String[]{"S31InspirationKeyboard", "S34ClipboardBombKeyboard",
                "S32PCSettingKeyboard", "S35RequestAIKeyboard"}) {
            PhotoPage page = PhotoPage.forPanel(k + suffix);
            assertNotEquals(suffix, PhotoPage.HIDDEN, page);
            assertFalse(suffix, page.sharesKeyboard);
        }
    }

    @Test public void symbolAndEmojiPanelsKeepTheirCategoryControls() {
        PhotoPage symbols = PhotoPage.forPanel(HOST + "keyboard.selfdraw.S5SymbolKeyboard");
        PhotoPage emoji = PhotoPage.forPanel(HOST + "keyboard.selfdraw.S11EmojiKeyboard");
        assertTrue(symbols.sharesKeyboard && emoji.sharesKeyboard);
        assertArrayEquals(new int[]{0x7f090499}, symbols.covers);
        assertArrayEquals(new int[]{0x7f090496, 0x7f090495}, emoji.covers);
    }

    @Test public void bothChooserEntrancesUseOneImageAndKeepTheCardGrid() {
        PhotoPage inline = PhotoPage.forPanel(HOST + "view.settingkeyboard.S10SettingKeyboardTypeView");
        PhotoPage full = PhotoPage.forPanel(HOST + "keyboard.S30KeyboardChooseKeyboard");
        assertTrue(inline.sharesKeyboard);
        assertFalse(full.sharesKeyboard);
        assertFalse(PhotoPage.CLIPBOARD.sharesKeyboard);
        assertArrayEquals(new int[]{0x7f0900a8, 0x7f090167}, inline.covers);
        assertArrayEquals(new int[]{0x7f090595, 0x7f0902d8, 0x7f0900a8, 0x7f090167}, full.covers);
        for (boolean dark : new boolean[]{false, true}) {
            assertEquals(inline.tint(dark), full.tint(dark));
            assertEquals(CouiPalette.readingTint(dark), full.tint(dark));
            assertEquals(0, PhotoPage.KEYBOARD.tint(dark));
        }
    }

    @Test public void renumberedPanelContainersResolveByName() {
        var symbols = java.util.Map.ofEntries(
                java.util.Map.entry("s5_symbol_content_container", 0x7f090499),
                java.util.Map.entry("s11_emoji_content_container", 0x7f090495),
                java.util.Map.entry("s11_emoji_title_board", 0x7f090496),
                java.util.Map.entry("below_bg_fl", 0x7f0900a8),
                java.util.Map.entry("content_container_fl", 0x7f090167),
                java.util.Map.entry("title_container_ll", 0x7f090595),
                java.util.Map.entry("keyboard_choose_container", 0x7f0902d8),
                java.util.Map.entry("custom_tool_below_bg_fl", 0x7f0901a8),
                java.util.Map.entry("custom_tool_content_container_fl", 0x7f0901a9),
                java.util.Map.entry("custom_tool_setting_base_grid_view_bg", 0x7f0901ac),
                java.util.Map.entry("plus_mode_bg", 0x7f0903d8),
                java.util.Map.entry("cl_content", 0x7f090125),
                java.util.Map.entry("correction_detail_sv", 0x7f090174),
                java.util.Map.entry("recommend_info_container_rv", 0x7f090403),
                java.util.Map.entry("logo_container_rl", 0x7f090329),
                java.util.Map.entry("ime_pc_view", 0x7f090298),
                java.util.Map.entry("header_container_cl", 0x7f09026c),
                java.util.Map.entry("container_bottom_out", 0x7f090161),
                java.util.Map.entry("container_bottom", 0x7f090160),
                java.util.Map.entry("container_sv", 0x7f090163),
                java.util.Map.entry("voice_input_view", 0x7f090638));
        var ids = HostResources.bind((type, name) -> "id".equals(type) && symbols.containsKey(name)
                ? symbols.get(name) + 0x1000 : 0);
        assertEquals(0x7f091638, ids.resource(0x7f090638));
        for (PhotoPage page : PhotoPage.values()) {
            for (int id : page.covers) {
                assertEquals(id + 0x1000, ids.resource(id));
                assertEquals(id, ids.reference(id + 0x1000));
            }
        }
    }
}
