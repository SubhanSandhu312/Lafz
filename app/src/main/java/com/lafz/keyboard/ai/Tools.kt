package com.lafz.keyboard.ai

/** The eight feature areas of the report, in the colours of its Figure 2. */
enum class Area(val label: String, val hue: Int) {
    Writing("Smarter writing", 0),
    Students("Students", 1),
    Work("Professionals", 2),
    Culture("Cultural and local", 3),
    Social("Social media", 4),
    Coding("Coding", 7),
}

data class Choice(val label: String, val options: List<String>)

/** A form plus a prompt. Adding an entry here adds a tool to the app and to the keyboard. */
data class Tool(
    val id: String,
    val area: Area,
    val title: String,
    val about: String,
    val hint: String,
    val sample: String,
    val choices: List<Choice> = emptyList(),
    val results: Int = 3,
    val inputOptional: Boolean = false,
    val prompt: (List<String>) -> String,
)

object Tools {
    private val code = Choice("Code in", listOf("Auto", "Python", "Java", "C++", "C", "JavaScript", "Kotlin", "HTML and CSS", "SQL"))
    private val language = Choice("Language", listOf("English", "Roman Urdu", "Urdu", "Pashto", "Punjabi", "Sindhi", "Hindi"))

    val all = listOf(
        Tool("explain", Area.Students, "Explain this", "Confusing text in simple words", "Paste the confusing text",
            "Photosynthesis is the process by which autotrophs convert light energy into chemical energy.",
            listOf(Choice("Explain in", listOf("Simple English", "Roman Urdu", "Urdu")), Choice("Level", listOf("School", "College", "University"))), 1,
        ) { "Explain the text in ${it[0]} for a ${it[1].lowercase()} student. Start with one plain sentence, then two to four short points on new lines starting with \"• \", then one everyday example." },
        Tool("simplify", Area.Students, "Paraphrase and simplify", "Academic text in easier words", "Paste a paragraph",
            "The proliferation of ubiquitous computing has engendered profound societal ramifications.",
            listOf(Choice("Make it", listOf("Simpler", "Academic", "Shorter", "More original"))),
        ) { "Paraphrase the text and make it ${it[0].lowercase()}. Keep the meaning and every fact." },
        Tool("assignment", Area.Students, "Assignment helper", "Rough points into an outline or intro", "Your topic or rough points",
            "effects of social media on students, sleep, focus, some benefits too",
            listOf(Choice("I need", listOf("Outline", "Introduction", "Conclusion"))), 1,
        ) { "Write a clear ${it[0].lowercase()} for a student assignment from these rough points. An outline uses numbered headings with short sub-points on new lines. An introduction or conclusion is one strong paragraph. Do not invent statistics or sources." },
        Tool("math", Area.Students, "Maths and word problems", "Step-by-step working", "Type a problem",
            "A shirt costs Rs 2400 after a 20% discount. What was the original price?",
            listOf(Choice("Show", listOf("Steps", "Answer only"))), 1,
        ) { "Solve the problem carefully and check the result. ${if (it[0] == "Steps") "Show numbered steps on separate lines, then a last line starting with \"Answer: \"." else "Give only the final answer with its unit."}" },

        Tool("cv", Area.Work, "CV bullets and cover letter", "From a job title to polished lines", "Job title and anything you have done",
            "Android developer intern, built 3 apps at university, know Kotlin",
            listOf(Choice("Write", listOf("CV bullets", "Cover letter"))), 1,
        ) { if (it[0] == "CV bullets") "Write CV bullet points on new lines, each starting with \"• \" and an action verb. Write one bullet for each fact given and stop there, even if that is only two. Never add duties, tools or results that were not mentioned." else "Write a warm, specific cover letter under 170 words. Use only facts given and put [brackets] where details are missing." },
        Tool("linkedin", Area.Work, "LinkedIn writer", "A post or smart comment from a rough idea", "Your rough idea",
            "finished my first android app with my team, learned a lot about teamwork",
            listOf(Choice("Write a", listOf("Post", "Comment")), Choice("Voice", listOf("Humble", "Confident", "Storytelling"))),
        ) { "Write a LinkedIn ${it[0].lowercase()} in a ${it[1].lowercase()} voice. A post has a strong first line, short lines and at most three hashtags. A comment is one or two thoughtful sentences. Avoid clichés." },
        Tool("subject", Area.Work, "Email subject lines", "Suggestions from what you wrote", "Paste your email",
            "Dear Sir, I am writing to ask whether I can submit the lab report on Monday because our group member is ill.",
            listOf(Choice("Feel", listOf("Clear", "Urgent", "Friendly"))), 4,
        ) { "Suggest email subject lines that feel ${it[0].lowercase()}. Each under 9 words." },
        Tool("meeting", Area.Work, "Notes to action items", "Messy notes into a clean to-do list", "Paste your meeting notes",
            "sara will do slides by thurs, bilal testing the app, zain fix keyboard bug before demo on friday",
            emptyList(), 1,
        ) { "Turn the notes into a clean to-do list. One task per line as \"☐ Task. Owner, deadline\". Leave out owner or deadline when unknown. Add a last line starting with \"Decisions: \" only if there were any." },

        Tool("shayari", Area.Culture, "Shayari", "Couplets matched to your mood", "What is on your heart? (optional)",
            "missing old friends from school",
            listOf(Choice("Mood", listOf("Love", "Longing", "Friendship", "Hope", "Sadness", "Motivation")), Choice("Script", listOf("Urdu", "Roman Urdu"))), 3, true,
        ) { "Compose original two-line Urdu couplets (sher) about ${it[0].lowercase()}, written in ${if (it[1] == "Urdu") "Urdu script" else "Roman Urdu"}. Follow classical style with matching metre and rhyme. They must be new; do not quote or imitate a specific known sher, and do not name a poet. Put the two lines on separate lines." },
        Tool("occasion", Area.Culture, "Occasion messages", "Eid, weddings, condolences and more", "Who is it for? (optional)",
            "my teacher, very respected",
            listOf(Choice("Occasion", listOf("Eid", "Ramadan", "Birthday", "Wedding", "Condolence", "New baby", "Exam success", "Get well")), language), 3, true,
        ) { "Write three different ${it[0]} messages in ${it[1]}, each as its own item. ${if (it[0] == "Condolence") "Be gentle and simple, with no exclamation marks or cheerful emojis." else if (it[0] == "Get well") "Be caring and hopeful." else "This is a happy occasion, so sound warm and joyful."} The text says who the message is for. Suitable for Pakistani culture. Two to three sentences each." },
        Tool("translate", Area.Culture, "Seven-language converter", "Roman Urdu, Urdu, English and four more", "Type in any mix of languages",
            "Kal meeting hai, please time pe aa jana",
            listOf(language), 1,
        ) { "Convert the text into ${it[0]}${if (it[0] == "Punjabi") " in Shahmukhi script" else if (it[0] == "Hindi") " in Devanagari script" else ""}. Write it the way an educated native speaker would text it, with correct grammar and standard spelling. Keep names, numbers and emojis." },

        Tool("caption", Area.Social, "Captions and hashtags", "For Instagram and TikTok", "What is the photo or video about?",
            "sunset at hawksbay with cousins",
            listOf(Choice("For", listOf("Instagram", "TikTok")), Choice("Vibe", listOf("Aesthetic", "Funny", "Short", "Desi"))),
        ) { "Write ${it[0]} captions with a ${it[1].lowercase()} vibe. After each caption add a blank line and 5 relevant hashtags." },
        Tool("bio", Area.Social, "Bio writer", "Instagram, LinkedIn or dating", "A few facts about you",
            "CS student from Karachi, love chai, cricket and coding",
            listOf(Choice("For", listOf("Instagram", "LinkedIn", "Dating app")), Choice("Voice", listOf("Clean", "Witty", "Poetic"))),
        ) { "Write ${it[0]} bios in a ${it[1].lowercase()} voice using only the facts given. Instagram under 150 characters, dating app under 300, LinkedIn one short paragraph." },
        Tool("emoji", Area.Social, "Emoji translator", "Sentence to emojis and back", "A sentence, or a string of emojis",
            "I was so tired but the chai saved me",
            listOf(Choice("Direction", listOf("Into emojis", "Explain emojis"))),
        ) { if (it[0] == "Into emojis") "Translate the sentence into emojis only, no words." else "Explain in simple words what this emoji-heavy message most likely means. One sentence per option, from most to least likely." },

        // The first two have prompts of their own in LafzAi, because spaces and line breaks matter in code.
        Tool("codefix", Area.Coding, "Fix my code", "Corrects syntax and logic errors", "Paste your code",
            "def average(numbers)\n    total = 0\n    for n in numbers:\n        total = n\n    return total / len(number)",
            listOf(code), 1,
        ) { "" },
        Tool("codewrite", Area.Coding, "Write code", "You describe it, you get only the code", "Describe the code you need",
            "python function that checks if a word is a palindrome",
            listOf(code), 1,
        ) { "" },
        Tool("codeexplain", Area.Coding, "Explain code", "What it does, step by step", "Paste the code",
            "for i in range(1, 11):\n    print(5 * i)",
            listOf(Choice("In", listOf("English", "Roman Urdu", "Urdu"))), 1,
        ) { "The text is program code. Explain in simple ${it[0]} to a first-year student what it does. Start with one plain sentence, then the main steps, each on its own line starting with \"• \", then one line on what it prints or returns." },
    )

    fun find(id: String) = all.first { it.id == id }
}
