package app.pagereprise

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class QuestionChoicesTest {
    @Test fun layoutsRequireACompleteUnambiguousSetOfOptions() {
        val choices = "A. 0\n\nB、1\nC．2\nD) 3"
        val question = questionChoices("求极限。\n\n" + choices)
        assertEquals(QuestionChoices("求极限。", listOf("0", "1", "2", "3")), question)
        assertNull(questionChoices("    A. 0\n    B. 1\n    C. 2\n    D. 3"))
        assertNull(questionChoices(choices + "\n\n还有第二问。"))
        assertNull(questionChoices("A. 1\nB. 2\nC. 3\nD. 4\n\n" + choices))
    }

    @Test fun answerLabelsRequireAUniqueExplicitChoice() {
        assertEquals('B', explicitChoiceAnswer(listOf("参考答案：B\n\n代入求得。")))
        assertNull(explicitChoiceAnswer(listOf("所以只能排除 B。")))
        assertNull(explicitChoiceAnswer(listOf("答案：B", "答案：A")))
        assertNull(explicitChoiceAnswer(listOf("答案：B", "参考答案：AB")))
        assertNull(explicitChoiceAnswer(listOf("```text\n答案：B\n```")))
    }
}
