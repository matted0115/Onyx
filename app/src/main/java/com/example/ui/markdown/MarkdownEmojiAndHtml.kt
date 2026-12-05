package com.example.ui.markdown

import androidx.compose.ui.graphics.Color
import java.util.Locale

/**
 * Expands standard GitHub/Markdown `:shortcode:` emojis and decodes common HTML entities
 * while strictly ignoring inline code spans (backticks) so code snippets remain untouched.
 */
object MarkdownEmojiAndHtml {

    private val EMOJI_MAP: Map<String, String> = mapOf(
        // Reactions & Faces
        "smile" to "😄", "grinning" to "😀", "smiley" to "😃", "grin" to "😁", "joy" to "😂",
        "rofl" to "🤣", "blush" to "😊", "innocent" to "😇", "slightly_smiling_face" to "🙂",
        "wink" to "😉", "heart_eyes" to "😍", "star_struck" to "🤩", "yum" to "😋",
        "thinking" to "🤔", "thinking_face" to "🤔", "raised_eyebrow" to "🤨", "neutral_face" to "😐",
        "expressionless" to "😑", "smirk" to "😏", "unamused" to "😒", "rolling_eyes" to "🙄",
        "grimacing" to "😬", "relieved" to "😌", "pensive" to "😔", "sleepy" to "😪",
        "sleeping" to "😴", "sunglasses" to "😎", "nerd_face" to "🤓", "monocle_face" to "🧐",
        "confused" to "😕", "worried" to "😟", "slightly_frowning_face" to "🙁", "open_mouth" to "😮",
        "hushed" to "😯", "astonished" to "😲", "flushed" to "😳", "pleading_face" to "🥺",
        "cry" to "😢", "sob" to "😭", "scream" to "😱", "sweat_smile" to "😅", "sweat" to "😓",
        "tired_face" to "😫", "triumph" to "😤", "rage" to "😡", "angry" to "😠",
        "mind_blown" to "🤯", "exploding_head" to "🤯", "partying_face" to "🥳", "shushing_face" to "🤫",
        "saluting_face" to "🫡", "melting_face" to "🫠", "skull" to "💀", "robot" to "🤖",
        "ghost" to "👻", "alien" to "👽", "poop" to "💩",

        // Hands & People
        "thumbsup" to "👍", "+1" to "👍", "thumbsdown" to "👎", "-1" to "👎",
        "ok_hand" to "👌", "clap" to "👏", "raised_hands" to "🙌", "pray" to "🙏",
        "handshake" to "🤝", "muscle" to "💪", "wave" to "👋", "point_right" to "👉",
        "point_left" to "👈", "point_up" to "☝️", "point_down" to "👇", "v" to "✌️",
        "crossed_fingers" to "🤞", "eyes" to "👀", "brain" to "🧠",

        // Status, Checks & Alerts
        "white_check_mark" to "✅", "check" to "✅", "heavy_check_mark" to "✔️",
        "ballot_box_with_check" to "☑️", "x" to "❌", "cross_mark" to "❌", "negative_squared_cross_mark" to "❎",
        "warning" to "⚠️", "exclamation" to "❗", "question" to "❓", "no_entry" to "⛔",
        "no_entry_sign" to "🚫", "prohibited" to "🚫", "stop_sign" to "🛑",
        "information_source" to "ℹ️", "sos" to "🆘", "new" to "🆕", "free" to "🆓",
        "up" to "🆙", "cool" to "🆒", "ok" to "🆗", "100" to "💯",
        "red_circle" to "🔴", "orange_circle" to "🟠", "yellow_circle" to "🟡",
        "green_circle" to "🟢", "blue_circle" to "🔵", "purple_circle" to "🟣",
        "white_circle" to "⚪", "black_circle" to "⚫", "large_blue_diamond" to "🔷",

        // Dev, Tech & Objects
        "rocket" to "🚀", "fire" to "🔥", "sparkles" to "✨", "zap" to "⚡", "boom" to "💥",
        "star" to "⭐", "star2" to "🌟", "dizzy" to "💫", "tada" to "🎉", "confetti_ball" to "🎊",
        "trophy" to "🏆", "medal" to "🏅", "crown" to "👑", "gem" to "💎", "dart" to "🎯",
        "bulb" to "💡", "flashlight" to "🔦", "mag" to "🔍", "mag_right" to "🔎",
        "lock" to "🔒", "unlock" to "🔓", "key" to "🔑", "shield" to "🛡️",
        "wrench" to "🔧", "hammer" to "🔨", "hammer_and_wrench" to "🛠️", "gear" to "⚙️",
        "nut_and_bolt" to "🔩", "link" to "🔗", "paperclip" to "📎", "pushpin" to "📌",
        "bookmark" to "🔖", "label" to "🏷️", "package" to "📦", "inbox_tray" to "📥",
        "outbox_tray" to "📤", "email" to "📧", "memo" to "📝", "pencil" to "📝",
        "pencil2" to "✏️", "book" to "📖", "books" to "📚", "bookmark_tabs" to "📑",
        "page_facing_up" to "📄", "clipboard" to "📋", "file_folder" to "📁", "open_file_folder" to "📂",
        "calendar" to "📅", "clock" to "🕒", "stopwatch" to "⏱️", "hourglass" to "⏳",
        "alarm_clock" to "⏰", "bell" to "🔔", "mega" to "📣", "loudspeaker" to "📢",
        "speech_balloon" to "💬", "thought_balloon" to "💭", "computer" to "💻",
        "desktop_computer" to "🖥️", "keyboard" to "⌨️", "iphone" to "📱", "battery" to "🔋",
        "electric_plug" to "🔌", "satellite" to "📡", "globe_with_meridians" to "🌐",
        "earth_americas" to "🌎", "earth_asia" to "🌏", "world_map" to "🗺️",
        "compass" to "🧭", "bar_chart" to "📊", "chart_with_upwards_trend" to "📈",
        "chart_with_downwards_trend" to "📉", "bug" to "🐛", "beetle" to "🪲",
        "test_tube" to "🧪", "microscope" to "🔬", "telescope" to "🔭", "dna" to "🧬",
        "art" to "🎨", "camera" to "📷", "video_camera" to "📹", "headphones" to "🎧",
        "microphone" to "🎤", "musical_note" to "🎵", "notes" to "🎶", "speaker" to "🔊",
        "mute" to "🔇", "movie_camera" to "🎥", "clapper" to "🎬",

        // Nature, Food & Hearts
        "heart" to "❤️", "orange_heart" to "🧡", "yellow_heart" to "💛", "green_heart" to "💚",
        "blue_heart" to "💙", "purple_heart" to "💜", "black_heart" to "🖤", "white_heart" to "🤍",
        "broken_heart" to "💔", "sparkling_heart" to "💖", "sun" to "☀️", "sunny" to "☀️",
        "cloud" to "☁️", "rain" to "🌧️", "rainbow" to "🌈", "snowflake" to "❄️",
        "ocean" to "🌊", "seedling" to "🌱", "evergreen_tree" to "🌲", "leaf" to "🍃",
        "coffee" to "☕", "tea" to "🍵", "pizza" to "🍕", "cake" to "🍰", "apple" to "🍎",

        // Arrows & Navigation
        "arrow_right" to "➡️", "arrow_left" to "⬅️", "arrow_up" to "⬆️", "arrow_down" to "⬇️",
        "arrow_upper_right" to "↗️", "arrow_lower_right" to "↘️", "arrows_counterclockwise" to "🔄",
        "repeat" to "🔁", "fast_forward" to "⏩", "rewind" to "⏪", "play_or_pause_button" to "⏯️"
    )

    private val EMOJI_SHORTCODE_REGEX = Regex(""":([a-zA-Z0-9_+-]{1,36}):""")
    private val HTML_ENTITY_REGEX = Regex("""&(#x[0-9a-fA-F]+|#[0-9]+|[a-zA-Z]+);""")
    private val HEX_COLOR_REGEX = Regex("""^#([0-9a-fA-F]{6}|[0-9a-fA-F]{8})$""")
    private val BR_TAG_REGEX = Regex("""<br\s*/?>""", RegexOption.IGNORE_CASE)

    private val NAMED_ENTITIES: Map<String, String> = mapOf(
        "amp" to "&",
        "lt" to "<",
        "gt" to ">",
        "quot" to "\"",
        "apos" to "'",
        "nbsp" to "\u00A0",
        "mdash" to "—",
        "ndash" to "–",
        "hellip" to "…",
        "copy" to "©",
        "reg" to "®",
        "trade" to "™",
        "times" to "×",
        "divide" to "÷",
        "plusmn" to "±",
        "deg" to "°",
        "rarr" to "→",
        "larr" to "←",
        "uarr" to "↑",
        "darr" to "↓",
        "harr" to "↔",
        "bull" to "•",
        "middot" to "·",
        "lsquo" to "‘",
        "rsquo" to "’",
        "ldquo" to "“",
        "rdquo" to "”",
        "laquo" to "«",
        "raquo" to "»",
        "check" to "✓",
        "cross" to "✗"
    )

    fun lookupEmoji(shortcode: String): String? =
        EMOJI_MAP[shortcode.lowercase(Locale.US)]

    fun replaceEmojiShortcodes(text: String): String {
        if (':' !in text) return text
        return EMOJI_SHORTCODE_REGEX.replace(text) { m ->
            EMOJI_MAP[m.groupValues[1].lowercase(Locale.US)] ?: m.value
        }
    }

    fun decodeHtmlEntities(text: String): String {
        if ('&' !in text) return text
        return HTML_ENTITY_REGEX.replace(text) { m ->
            val key = m.groupValues[1]
            when {
                key.startsWith("#x", ignoreCase = true) -> {
                    val code = key.drop(2).toIntOrNull(16)
                    if (code != null && code in 32..0x10FFFF) String(Character.toChars(code)) else m.value
                }
                key.startsWith("#") -> {
                    val code = key.drop(1).toIntOrNull(10)
                    if (code != null && code in 32..0x10FFFF) String(Character.toChars(code)) else m.value
                }
                else -> NAMED_ENTITIES[key] ?: NAMED_ENTITIES[key.lowercase(Locale.US)] ?: m.value
            }
        }
    }

    /**
     * Parses a `#RRGGBB` or `#AARRGGBB` hex string (used for live color swatches on inline code).
     */
    fun parseHexColor(raw: String): Color? {
        val trimmed = raw.trim()
        val match = HEX_COLOR_REGEX.matchEntire(trimmed) ?: return null
        val hex = match.groupValues[1]
        val argb = if (hex.length == 6) {
            (0xFF000000L or hex.toLong(16)).toInt()
        } else {
            hex.toLong(16).toInt()
        }
        return Color(argb)
    }

    /**
     * Converts HTML `<br>` / `<br/>` tags inside prose or table cells into real newlines.
     */
    fun normalizeLineBreakTags(text: String): String {
        if (!text.contains("<br", ignoreCase = true)) return text
        return BR_TAG_REGEX.replace(text, "\n")
    }
}
