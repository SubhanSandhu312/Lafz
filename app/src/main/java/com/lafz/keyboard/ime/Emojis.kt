package com.lafz.keyboard.ime

import android.graphics.Paint

/** The emoji of the keyboard in six groups, and the GIFs drawn for Lafz. */
object Emojis {
    private fun list(s: String) = s.trim().split(" ")
    val groups = listOf(
        "😊" to list("😀 😃 😄 😁 😆 😅 😂 🤣 🥲 😊 😇 🙂 🙃 😉 😌 😍 🥰 😘 😋 😛 😜 🤪 😎 🤩 🥳 😏 😒 😞 😔 😟 😕 🙁 😣 😖 😫 😩 🥺 😢 😭 😤 😠 😡 🤯 😳 🥵 🥶 😱 😨 😰 😥 😓 🤗 🤔 🤭 🤫 🤥 😶 😐 😑 😬 🙄 😯 😲 🥱 😴 🤤 😵 🤐 🤢 🤧 😷 🤒 🤕 🤑 🤠 😈 👻 💀 🤖"),
        "🤲" to list("👋 🤚 ✋ 👌 🤌 🤏 ✌️ 🤞 🤟 🤘 🤙 👈 👉 👆 👇 ☝️ 👍 👎 ✊ 👊 🤛 🤜 👏 🙌 👐 🤲 🤝 🙏 ✍️ 💅 💪 🫶 🫂 👀 🙋 🙆 🙅 🤷 🤦 🙇 💁 🧕 👳 👨‍🎓 👩‍🎓 👨‍💻 👩‍💻 👨‍🏫 👩‍🏫 👶 👵 👴 👪"),
        "❤️" to list("❤️ 🧡 💛 💚 💙 💜 🖤 🤍 🤎 💔 ❣️ 💕 💞 💓 💗 💖 💘 💝 ✨ ⭐ 🌟 💫 🔥 💥 💯 ✅ ❌ ❓ ❗ ⚠️ 🔔 🎵 🎶 💤 💬 💭"),
        "🌙" to list("🌙 🕌 🕋 📿 🤲 🇵🇰 ☪️ 🐐 🐄 🐑 🌹 🌸 🌼 🌻 🌷 💐 🥀 🍀 🌿 🌳 🌴 ☀️ 🌤️ ⛅ 🌧️ ⛈️ ❄️ 🌈 🌊 🌅 🌃 🏔️ 🐱 🐶 🦁 🐯 🐦 🕊️ 🦋 🐝"),
        "🍛" to list("🍛 🍚 🍗 🍖 🥘 🍲 🥙 🌯 🍔 🍟 🍕 🥪 🌮 🍳 🍞 🧀 🥗 🍿 🍦 🍩 🍪 🎂 🍰 🍫 🍬 🍯 ☕ 🫖 🍵 🥛 🥤 🧃 🧊 🥭 🍎 🍌 🍇 🍉 🍓 🍊 🌶️ 🧅 🥔"),
        "🏏" to list("🏏 ⚽ 🏀 🏐 🎾 🏓 🥊 🏆 🥇 🎮 🎯 🎲 🎨 🎤 🎧 🎸 🎬 📚 📖 📝 ✏️ 🎓 💼 📅 📌 📎 💻 📱 📷 💡 🔋 🔑 🔒 💰 💳 🎁 🎉 🎊 🎈 🪔 🚗 🛵 🛺 🚌 🚆 ✈️ 🚀 🏠 🏫 🏥 🏦"),
    )
    private val pen = Paint()
    /** Older phones miss newer emoji, so anything this one cannot draw is left out instead of showing an empty box. */
    val shown by lazy { groups.map { (_, all) -> all.filter(pen::hasGlyph) } }
    /** Names match the files in assets/gifs. */
    val gifs = listOf(
        "shukriya" to "Shukriya", "eid" to "Eid Mubarak", "haha" to "Haha", "chai" to "Chai", "sorry" to "Maaf kar do", "love" to "Bohat pyar",
        "party" to "Mubarak ho", "luck" to "Best of luck", "ok" to "Theek hai", "night" to "Shab bakhair", "hug" to "Jhappi",
    )
}
