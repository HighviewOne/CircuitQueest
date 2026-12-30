package com.circuitqueest.app.viewmodel

import androidx.lifecycle.SavedStateHandle
import com.circuitqueest.app.data.content.Question
import com.circuitqueest.app.data.content.Quiz
import com.circuitqueest.app.data.content.TopicsService
import com.circuitqueest.app.data.db.entity.MissedQuestion
import com.circuitqueest.app.data.repository.ProgressRepository
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.eq
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.times
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever

@OptIn(ExperimentalCoroutinesApi::class)
class QuizViewModelTest {

    private val testDispatcher = UnconfinedTestDispatcher()
    private val topicId = "ohms_law"
    private val quiz = TopicsService.allTopics.first { it.id == topicId }.quiz
    private val questions = quiz.questions   // the fixed (multiple-choice) part of the pool

    @Before
    fun setup() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun makeViewModel(repository: ProgressRepository) =
        QuizViewModel(repository, SavedStateHandle(mapOf("topicId" to topicId)))

    private fun QuizViewModel.answerCurrentCorrectly() {
        when (val q = currentQuestion.value!!) {
            is Question.MultipleChoice -> answerMultipleChoice(q.correctIndex)
            is Question.NumericInput -> answerNumeric(q.correctAnswer)
        }
    }

    @Test
    fun nextQuestion_withoutAnswer_doesNotAdvance() {
        val viewModel = makeViewModel(mock())

        viewModel.nextQuestion()

        assertEquals(0, viewModel.quizState.value.currentIndex)
    }

    @Test
    fun nextQuestion_tappedRepeatedlyOnLastQuestion_savesOnce() = runTest {
        val repository: ProgressRepository = mock()
        whenever(repository.recordQuizResult(any(), any(), any())).thenReturn(0)
        val viewModel = makeViewModel(repository)

        repeat(quiz.attemptSize - 1) {
            viewModel.answerCurrentCorrectly()
            viewModel.nextQuestion()
        }
        viewModel.answerCurrentCorrectly()
        viewModel.nextQuestion()
        viewModel.nextQuestion()
        viewModel.nextQuestion()

        verify(repository, times(1)).recordQuizResult(any(), any(), any())
    }

    @Test
    fun quizComplete_carriesXpAwardedByRepository() = runTest {
        val repository: ProgressRepository = mock()
        whenever(repository.recordQuizResult(any(), any(), any())).thenReturn(170)
        val viewModel = makeViewModel(repository)

        repeat(quiz.attemptSize) {
            viewModel.answerCurrentCorrectly()
            viewModel.nextQuestion()
        }

        assertTrue(viewModel.quizComplete.value)
        assertEquals(170, viewModel.quizState.value.xpEarned)
        assertEquals(quiz.attemptSize, viewModel.quizState.value.score)
    }

    @Test
    fun nextQuestion_midQuiz_doesNotSave() = runTest {
        val repository: ProgressRepository = mock()
        val viewModel = makeViewModel(repository)

        viewModel.answerCurrentCorrectly()
        viewModel.nextQuestion()

        assertEquals(1, viewModel.quizState.value.currentIndex)
        verify(repository, never()).recordQuizResult(any(), any(), any())
    }

    // ── Restored after Android kills the app ────────────────────────────────

    /** A new view model from the state Android would have saved. */
    private fun SavedStateHandle.restored() = SavedStateHandle(keys().associateWith { get<Any?>(it) })

    @Test
    fun killedMidQuiz_comesBackToTheSameQuestionsPositionAndScore() = runTest {
        val handle = SavedStateHandle(mapOf("topicId" to topicId))
        val before = QuizViewModel(mock(), handle)
        repeat(3) {
            before.answerCurrentCorrectly()
            before.nextQuestion()
        }

        val after = QuizViewModel(mock(), handle.restored())

        assertEquals(before.drawnQuestions, after.drawnQuestions)
        assertEquals(before.quizState.value, after.quizState.value)
        assertEquals(before.currentQuestion.value, after.currentQuestion.value)
        assertEquals(null, after.feedback.value)
    }

    @Test
    fun killedAfterAnswering_showsTheResultAgain_andCannotScoreTwice() = runTest {
        val handle = SavedStateHandle(mapOf("topicId" to topicId))
        val before = QuizViewModel(mock(), handle)
        before.answerCurrentCorrectly()

        val after = QuizViewModel(mock(), handle.restored())
        assertEquals(before.feedback.value, after.feedback.value)
        after.answerCurrentCorrectly()

        assertEquals(1, after.quizState.value.score)
    }

    @Test
    fun killedMidReview_keepsTheOriginalQueue() = runTest {
        val handle = SavedStateHandle(mapOf("topicId" to QuizViewModel.REVIEW_ALL, "review" to true))
        val repository: ProgressRepository = mock()
        whenever(repository.getMissedQuestions(null)).thenReturn(
            listOf(MissedQuestion(topicId, "ohm_ni1"), MissedQuestion(topicId, questions[0].id))
        )
        val before = QuizViewModel(repository, handle)
        before.answerCurrentCorrectly()
        before.nextQuestion()
        // The first answer cleared that question from the database
        val later: ProgressRepository = mock()
        whenever(later.getMissedQuestions(null)).thenReturn(listOf(MissedQuestion(topicId, questions[0].id)))

        val after = QuizViewModel(later, handle.restored())

        assertEquals(before.drawnQuestions, after.drawnQuestions)
        assertEquals(1, after.quizState.value.currentIndex)
    }

    // ── Review mode ─────────────────────────────────────────────────────────

    private fun makeReviewViewModel(repository: ProgressRepository, scope: String = QuizViewModel.REVIEW_ALL) =
        QuizViewModel(repository, SavedStateHandle(mapOf("topicId" to scope, "review" to true)))

    private val otherTopic = TopicsService.allTopics.first { it.id == "series_parallel" }

    @Test
    fun wrongAnswer_inNormalQuiz_isQueuedForReview() = runTest {
        val repository: ProgressRepository = mock()
        val viewModel = makeViewModel(repository)
        val first = viewModel.currentQuestion.value!!

        when (first) {
            is Question.MultipleChoice -> viewModel.answerMultipleChoice((first.correctIndex + 1) % first.options.size)
            is Question.NumericInput -> viewModel.answerNumeric(first.correctAnswer + 1_000)
        }

        verify(repository).recordAnswer(eq(topicId), eq(first.id), eq(false))
    }

    @Test
    fun reviewMode_loadsMissedQuestions_acrossTopics_skippingStale() = runTest {
        val repository: ProgressRepository = mock()
        whenever(repository.getMissedQuestions(null)).thenReturn(
            listOf(
                MissedQuestion(topicId, questions[2].id),
                MissedQuestion("removed_topic", "gone"),
                MissedQuestion(otherTopic.id, otherTopic.quiz.questions[0].id)
            )
        )

        val viewModel = makeReviewViewModel(repository)

        val state = viewModel.quizState.value
        assertTrue(state.isReview)
        assertFalse(state.isLoading)
        assertEquals(2, state.totalQuestions)
        assertEquals(questions[2].id, viewModel.currentQuestion.value?.id)
    }

    @Test
    fun reviewMode_recordsAnswersAgainstEachQuestionsOwnTopic() = runTest {
        val repository: ProgressRepository = mock()
        val otherQuestion = otherTopic.quiz.questions[0]
        whenever(repository.getMissedQuestions(null)).thenReturn(
            listOf(MissedQuestion(otherTopic.id, otherQuestion.id))
        )
        val viewModel = makeReviewViewModel(repository)

        viewModel.answerCurrentCorrectly()

        verify(repository).recordAnswer(eq(otherTopic.id), eq(otherQuestion.id), eq(true))
    }

    @Test
    fun reviewMode_finishes_withoutRecordingAttemptOrXp() = runTest {
        val repository: ProgressRepository = mock()
        whenever(repository.getMissedQuestions(topicId)).thenReturn(
            listOf(MissedQuestion(topicId, questions[0].id))
        )
        val viewModel = makeReviewViewModel(repository, scope = topicId)

        viewModel.answerCurrentCorrectly()
        viewModel.nextQuestion()

        assertTrue(viewModel.quizComplete.value)
        assertEquals(0, viewModel.quizState.value.xpEarned)
        verify(repository, never()).recordQuizResult(any(), any(), any())
    }

    @Test
    fun normalQuiz_drawsSevenDistinctQuestionsFromThePool() = runTest {
        val repository: ProgressRepository = mock()
        whenever(repository.recordQuizResult(any(), any(), any())).thenReturn(0)
        val viewModel = makeViewModel(repository)
        val seen = mutableListOf<String>()
        repeat(quiz.attemptSize) {
            seen += viewModel.currentQuestion.value!!.id
            viewModel.answerCurrentCorrectly()
            viewModel.nextQuestion()
        }

        assertEquals(Quiz.QUESTIONS_PER_ATTEMPT, viewModel.quizState.value.totalQuestions)
        assertEquals(seen.size, seen.toSet().size)
        assertTrue(quiz.questionIds.containsAll(seen))
    }

    @Test
    fun reviewMode_missedGeneratedQuestion_returnsWithItsIdAndFreshNumbers() = runTest {
        val repository: ProgressRepository = mock()
        whenever(repository.getMissedQuestions(null)).thenReturn(listOf(MissedQuestion(topicId, "ohm_ni1")))

        val viewModel = makeReviewViewModel(repository)

        val q = viewModel.currentQuestion.value
        assertTrue(q is Question.NumericInput)
        assertEquals("ohm_ni1", q.id)
        viewModel.answerCurrentCorrectly()
        verify(repository).recordAnswer(eq(topicId), eq("ohm_ni1"), eq(true))
    }

    @Test
    fun reviewMode_emptyQueue_hasNoQuestions() = runTest {
        val repository: ProgressRepository = mock()
        whenever(repository.getMissedQuestions(null)).thenReturn(emptyList())

        val viewModel = makeReviewViewModel(repository)

        assertEquals(0, viewModel.quizState.value.totalQuestions)
        assertFalse(viewModel.quizState.value.isLoading)
    }
}
