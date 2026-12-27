/* SPDX-License-Identifier: MPL-2.0 */
package local.wetype.couiglass;

/** Only these known IME panels may display a custom photo. IDs describe plates, never list cells. */
enum PhotoPage {
    KEYBOARD(true),
    SYMBOLS(true, 0x7f090499),
    EMOJI(true, 0x7f090496, 0x7f090495),
    INLINE_CHOICE(true, 0x7f0900a8, 0x7f090167),
    TOOLBAR_EDITOR(true, 0x7f0901a8, 0x7f0901a9, 0x7f0901ac),
    INLINE_GUIDE(true, 0x7f0900a8, 0x7f090167, 0x7f0903d8, 0x7f090125),
    CORRECTION(true, 0x7f090174),
    HANDWRITE_SEARCH(true),
    RECOMMENDATIONS(true, 0x7f090403),
    INFO(false),
    PC(false, 0x7f090329, 0x7f090298),
    AI(false, 0x7f09026c, 0x7f090161, 0x7f090160, 0x7f090163),
    FULL_CHOICE(false, 0x7f090595, 0x7f0902d8, 0x7f0900a8, 0x7f090167),
    CLIPBOARD(false),
    HIDDEN(false);

    private static final String HOST = "com.tencent.wetype.plugin.hld.";
    static final String SYMBOL_PANEL = HOST + "keyboard.selfdraw.S5SymbolKeyboard";
    static final String EMOJI_PANEL = HOST + "keyboard.selfdraw.S11EmojiKeyboard";
    static final String INLINE_CHOOSER = HOST + "view.settingkeyboard.S10SettingKeyboardTypeView";
    static final String INLINE_TOOLBAR = HOST + "view.settingkeyboard.S10SettingCustomToolbarView";
    static final String INLINE_PLUS = HOST + "view.settingkeyboard.S10SettingPlusModeOpenView";
    static final String INLINE_OFFLINE_VOICE = HOST + "view.settingkeyboard.S10SettingOfflineVoiceGuideView";
    static final String VOICE_BAR = HOST + "voice.ImeVoiceView";
    static final String KEYBOARD_CHOOSER = HOST + "keyboard.S30KeyboardChooseKeyboard";
    static final String CLIPBOARD_PANEL = HOST + "keyboard.S15CustomPhraseAndClipboardKeyboard";

    final boolean sharesKeyboard;
    final int[] covers;

    PhotoPage(boolean sharesKeyboard, int... covers) {
        this.sharesKeyboard = sharesKeyboard;
        this.covers = covers;
    }

    static PhotoPage forPanel(String name) {
        if (name == null) return KEYBOARD;
        return switch (name) {
            case SYMBOL_PANEL -> SYMBOLS;
            case EMOJI_PANEL -> EMOJI;
            case INLINE_CHOOSER -> INLINE_CHOICE;
            case INLINE_TOOLBAR -> TOOLBAR_EDITOR;
            case INLINE_PLUS, INLINE_OFFLINE_VOICE -> INLINE_GUIDE;
            case HOST + "keyboard.S20CorrectionKeyboard" -> CORRECTION;
            case HOST + "keyboard.selfdraw.S27HandwriteT9Keyboard",
                 HOST + "keyboard.selfdraw.S28HandwriteT26Keyboard" -> HANDWRITE_SEARCH;
            case HOST + "keyboard.S19RecommendKeyboard", HOST + "keyboard.S36GameKeyboard" -> RECOMMENDATIONS;
            case HOST + "keyboard.S21RecordPermissionKeyboard", HOST + "keyboard.S31InspirationKeyboard",
                 HOST + "keyboard.S34ClipboardBombKeyboard" -> INFO;
            case HOST + "keyboard.S32PCSettingKeyboard" -> PC;
            case HOST + "keyboard.S35RequestAIKeyboard" -> AI;
            case KEYBOARD_CHOOSER -> FULL_CHOICE;
            case CLIPBOARD_PANEL -> CLIPBOARD;
            default -> HIDDEN;
        };
    }

    int tint(boolean dark) {
        return switch (this) {
            case KEYBOARD, HIDDEN -> 0;
            // Small punctuation needs more separation from the photo than colourful emoji.
            case SYMBOLS -> dark ? 0x90121620 : 0x84F5F5F5;
            case EMOJI -> dark ? 0x80121620 : 0x68F5F5F5;
            case INLINE_GUIDE, INFO, AI, CORRECTION -> dark ? 0xA0121620 : 0x98F5F5F5;
            default -> CouiPalette.readingTint(dark);
        };
    }
}
