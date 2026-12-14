package app.nudge

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch

/** What a pop-up shows: a note's words, or a quiz's next questions. */
data class PopContent(val title: String, val text: String, val tag: String = "", val questions: List<Question> = emptyList()) {
    companion object {
        fun of(r: Reminder) = if (r.isQuiz) PopContent("", "", r.tag.ifBlank { r.heading }, r.nextQuestions())
        else PopContent(if (r.text.isBlank()) "" else r.title, r.text.ifBlank { r.title })
    }
}

private val NoRipple = MutableInteractionSource()

/**
 * The square-ish pop-up card. A note goes away when it's tapped anywhere; a quiz waits for an answer,
 * then "Got it". Taps beside the card do nothing.
 */
@Composable
fun PopCard(content: PopContent, onDone: () -> Unit, modifier: Modifier = Modifier) {
    val enter = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    var leaving by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { enter.animateTo(1f, tween(320)) }
    fun done() {
        if (leaving) return
        leaving = true
        scope.launch { enter.animateTo(0f, tween(220)); onDone() }
    }
    val quiz = content.questions.isNotEmpty()
    Column(
        modifier.fillMaxWidth().scale(0.94f + 0.06f * enter.value).alpha(enter.value)
            .clip(RoundedCornerShape(26.dp)).background(Paper).border(1.dp, Ink, RoundedCornerShape(26.dp))
            .then(if (quiz) Modifier else Modifier.clickable(NoRipple, null, onClickLabel = "Dismiss") { done() })
            .padding(start = 18.dp, end = 18.dp, top = 18.dp, bottom = 14.dp),
    ) {
        if (quiz) QuizBody(content, ::done) else {
            if (content.title.isNotBlank()) Caps(content.title, Modifier.padding(bottom = 8.dp), color = Ink)
            Text(content.text, fontFamily = SerifRead, fontSize = 27.sp, lineHeight = 33.sp, color = Ink)
            HorizontalDivider(Modifier.padding(top = 14.dp, bottom = 12.dp), color = Hairline)
            Row { Spacer(Modifier.weight(1f)); Pill("Got it", ::done, height = 36.dp, fontSize = 13.sp) }
        }
    }
}

@Composable
private fun QuizBody(content: PopContent, done: () -> Unit) {
    var index by remember { mutableIntStateOf(0) }
    var chosen by remember { mutableStateOf<Int?>(null) }
    val q = content.questions[index]
    val last = index == content.questions.lastIndex
    Row(verticalAlignment = Alignment.CenterVertically) {
        Caps(content.tag.ifBlank { "Pop quiz" }, Modifier.weight(1f), color = Ink)
        if (content.questions.size > 1) Caps("${index + 1}/${content.questions.size}")
    }
    Text(q.q, Modifier.padding(top = 10.dp, bottom = 14.dp), fontFamily = SerifRead, fontSize = 22.sp, lineHeight = 28.sp, color = Ink)
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        q.options.forEachIndexed { i, opt ->
            val answered = chosen != null
            val right = answered && i == q.answer
            val wrong = answered && i == chosen && i != q.answer
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp))
                    .background(if (right) Ink else Paper)
                    .border(if (wrong) 2.dp else 1.dp, if (answered && !right && !wrong) Hairline else Ink, RoundedCornerShape(14.dp))
                    .clickable(enabled = !answered) { chosen = i }
                    .padding(horizontal = 12.dp, vertical = 11.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    Modifier.size(22.dp).border(1.dp, if (right) Paper else Ink, CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    when {
                        right -> Icon(Icons.Outlined.Check, null, Modifier.size(14.dp), tint = Paper)
                        wrong -> Icon(Icons.Outlined.Close, null, Modifier.size(14.dp), tint = Ink)
                        else -> Text("ABCDEF"[i % 6].toString(), fontFamily = Sans, fontWeight = FontWeight.Bold, fontSize = 11.sp, color = Ink)
                    }
                }
                Text(
                    opt, Modifier.padding(start = 10.dp), fontFamily = Sans, fontSize = 14.5.sp, lineHeight = 20.sp,
                    color = if (right) Paper else if (answered && !wrong) Faint else Ink,
                    textDecoration = if (wrong) TextDecoration.LineThrough else null,
                )
            }
        }
    }
    if (chosen != null && q.explain.isNotBlank()) Body(q.explain, Modifier.padding(top = 10.dp))
    HorizontalDivider(Modifier.padding(top = 14.dp, bottom = 12.dp), color = Hairline)
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            if (chosen == null) "Pick an answer" else if (chosen == q.answer) "Nailed it." else "Not quite.",
            Modifier.weight(1f), fontFamily = Sans, fontSize = 13.sp, color = Muted,
        )
        Pill(
            if (last) "Got it" else "Next",
            { if (last) done() else { index++; chosen = null } },
            height = 36.dp, fontSize = 13.sp, enabled = chosen != null,
        )
    }
}

/** The pop-up over a blurred home screen, as it will look on the phone. */
@Composable
fun PopPreview(content: PopContent, onClose: () -> Unit) {
    Box(Modifier.fillMaxSize().background(Paper).clickable(NoRipple, null) {}) {
        FakeHome(Modifier.fillMaxSize().blur(14.dp).alpha(0.55f))
        Box(Modifier.fillMaxSize().background(Color.White.copy(alpha = 0.35f)))
        Column(
            Modifier.fillMaxSize().systemBarsPadding().padding(horizontal = 24.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            PopCard(content, onClose)
            Spacer(Modifier.height(16.dp))
            Pill("Close preview", onClose, icon = Icons.Outlined.Close, height = 38.dp, fontSize = 13.sp)
        }
    }
}

@Composable
private fun FakeHome(modifier: Modifier) {
    Column(modifier.systemBarsPadding().padding(28.dp)) {
        Text("9:41", fontFamily = Sans, fontWeight = FontWeight.Bold, fontSize = 44.sp, color = Ink)
        Text("Monday, 14 December", fontFamily = Sans, fontSize = 14.sp, color = Ink)
        Spacer(Modifier.height(36.dp))
        repeat(2) {
            Row(Modifier.fillMaxWidth().padding(vertical = 12.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                repeat(4) { Box(Modifier.size(54.dp).clip(CircleShape).border(2.dp, Ink, CircleShape)) }
            }
        }
        Spacer(Modifier.weight(1f))
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(30.dp)).border(2.dp, Ink, RoundedCornerShape(30.dp)).padding(14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) { repeat(4) { Box(Modifier.size(48.dp).clip(CircleShape).border(2.dp, Ink, CircleShape)) } }
    }
}
