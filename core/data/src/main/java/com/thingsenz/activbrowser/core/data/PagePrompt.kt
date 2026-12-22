package com.thingsenz.activbrowser.core.data

class PagePrompt(
    val title: String,
    val message: String = "",
    val input: String? = null,
    val asksPassword: Boolean = false,
    val choices: List<Choice> = emptyList(),
    val multipleChoice: Boolean = false,
    val canCancel: Boolean = true,
    val confirmLabel: String = "OK",
    val cancelLabel: String = "Cancel",
    private val onAnswer: (Answer?) -> Unit
) {

    class Choice(
        val id: String,
        val label: String,
        val selected: Boolean = false,
        val enabled: Boolean = true
    )

    class Answer(
        val text: String = "",
        val password: String = "",
        val choiceIds: List<String> = emptyList()
    )

    private var answered = false

    /** Engines crash or hang if a prompt is answered twice or never, so guard it here. */
    fun answer(answer: Answer?) {
        if (answered) return
        answered = true
        onAnswer(answer)
    }

    fun dismiss() = answer(null)

}