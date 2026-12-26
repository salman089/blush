package com.blushstudio.draw.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.blushstudio.draw.data.Badges
import com.blushstudio.draw.data.Streak
import com.blushstudio.draw.ui.I18n
import com.blushstudio.draw.ui.icons.BlushIcon
import com.blushstudio.draw.ui.icons.BlushIcons
import com.blushstudio.draw.ui.kit.Card
import com.blushstudio.draw.ui.kit.Hairline
import com.blushstudio.draw.ui.kit.Section
import com.blushstudio.draw.ui.theme.Blush
import com.blushstudio.draw.ui.theme.BlushType
import com.blushstudio.draw.ui.theme.Corner
import com.blushstudio.draw.ui.theme.Space
import com.blushstudio.draw.ui.theme.Txt
import java.time.YearMonth
import java.time.format.TextStyle

@Composable
private fun StreakCard(days: Set<Long>) {
    val c = Blush.colors
    val streak = Streak.current(days)
    Card(Modifier.fillMaxWidth()) {
        Row(Modifier.padding(Space.l), horizontalArrangement = Arrangement.spacedBy(Space.m), verticalAlignment = Alignment.CenterVertically) {
            Txt("$streak", BlushType.d4, color = c.acc)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Txt("day streak", BlushType.d3)
                Txt(I18n.n(Streak.best(days), "Best: %d day", "Best: %d days"), BlushType.t3)
                Txt(I18n.n(days.size, "%d drawing day in all", "%d drawing days in all"), BlushType.t3)
            }
        }
    }
}

@Composable
private fun Calendar(days: Set<Long>) {
    val c = Blush.colors
    val today = Streak.today()
    val month = YearMonth.now()
    val first = month.atDay(1)
    val lead = first.dayOfWeek.value - 1 // blank cells before the 1st (Monday first)
    Section(month.month.getDisplayName(TextStyle.FULL_STANDALONE, I18n.locale).replaceFirstChar { it.titlecase(I18n.locale) } + " " + month.year) {
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(Space.s), verticalArrangement = Arrangement.spacedBy(Space.xxs)) {
                Row(Modifier.fillMaxWidth().padding(vertical = Space.xxs)) {
                    I18n.weekdays().forEach { Txt(it, BlushType.t4, Modifier.weight(1f), color = c.ink2, textAlign = TextAlign.Center) }
                }
                val cells = lead + month.lengthOfMonth()
                for (row in 0 until (cells + 6) / 7) {
                    Row(Modifier.fillMaxWidth()) {
                        for (col in 0 until 7) {
                            val n = row * 7 + col - lead + 1
                            Box(Modifier.weight(1f).height(44.dp), contentAlignment = Alignment.Center) {
                                if (n in 1..month.lengthOfMonth()) {
                                    val day = first.plusDays((n - 1).toLong()).toEpochDay()
                                    val done = day in days
                                    Box(
                                        Modifier.size(36.dp).clip(CircleShape)
                                            .then(if (done) Modifier.background(c.acc) else Modifier)
                                            .then(if (day == today && !done) Modifier.border(2.dp, c.acc, CircleShape) else Modifier),
                                        contentAlignment = Alignment.Center,
                                    ) { Txt("$n", BlushType.t2, color = if (done) c.onAcc else if (day > today) c.ink2 else c.ink) }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun BadgeList(days: Set<Long>, drawings: Int) {
    val c = Blush.colors
    val badges = Badges.all(days, drawings)
    Section("Badges", action = I18n.f("%d of %d", badges.count { it.unlocked }, badges.size)) {
        Card(Modifier.fillMaxWidth()) {
            badges.forEachIndexed { i, b ->
                if (i > 0) Hairline()
                Row(Modifier.fillMaxWidth().padding(horizontal = Space.m, vertical = Space.s), horizontalArrangement = Arrangement.spacedBy(Space.m), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(40.dp).clip(RoundedCornerShape(Corner.s)).background(if (b.unlocked) c.wall else c.field), contentAlignment = Alignment.Center) {
                        BlushIcon(if (b.unlocked) BlushIcons.HeartFilled else BlushIcons.Lock, tint = if (b.unlocked) c.onWall else c.ink2, size = 20.dp)
                    }
                    Column(Modifier.weight(1f)) {
                        Txt(b.name, BlushType.t1)
                        Txt(if (b.unlocked) "Unlocked" else b.hint, BlushType.t3)
                    }
                }
            }
        }
    }
}

/** Streaks, a calendar of drawing days, and badges. */
@Composable
fun ActivityContent(wide: Boolean, days: Set<Long>, drawings: Int) {
    val twoColumns = androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp >= 840
    ScreenScaffold(wide) {
        Txt("Activity", BlushType.d1)
        if (twoColumns) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Space.l)) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Space.l)) { StreakCard(days); Calendar(days) }
                Column(Modifier.weight(1f)) { BadgeList(days, drawings) }
            }
        } else {
            StreakCard(days)
            Calendar(days)
            BadgeList(days, drawings)
        }
    }
}
