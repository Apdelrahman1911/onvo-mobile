package me.onvo.ui.feature.misc

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue
import kotlin.time.Instant
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toPersistentList
import me.onvo.domain.feature.feed.Post
import me.onvo.domain.feature.feed.PostContent
import me.onvo.domain.feature.feed.PostEngagement
import me.onvo.domain.feature.feed.PostThread
import me.onvo.domain.feature.feed.ViewerActions

class ThreadLayoutTest {
    @Test fun nestedRepliesAreCollapsedByDefaultButTopLevelCommentsStayVisible() {
        val thread = thread(node("a", "root"), node("b", "a"), node("c", "b"), node("other", "root"))
        val rows = buildThreadLayout(thread)
        assertEquals(listOf("root", "a", "other"), rows.map { it.post.id })
        assertTrue(rows[0].isExpanded)
        assertEquals(2, rows[0].directReplyCount)
        assertEquals(1, rows[1].directReplyCount)
        assertFalse(rows[1].isExpanded)
        assertFalse(rows[2].isExpanded)
        assertTrue(rows.all { it.showDivider && it.connectorAbove.isEmpty() && it.connectorBelow.isEmpty() })
    }

    @Test fun openingOneCommentRevealsOnlyItsDirectChildren() {
        val thread = thread(node("a", "root"), node("b", "a"), node("c", "b"), node("other", "root"))
        val rows = buildThreadLayout(thread, setOf("a"))
        assertEquals(listOf("root", "a", "b", "other"), rows.map { it.post.id })
        assertTrue(rows[1].isExpanded)
        assertFalse(rows[2].isExpanded)
        assertEquals(1, rows[2].directReplyCount)
        assertEquals("a", rows[2].parent?.id)
        assertEquals(setOf(0), rows[1].connectorBelow)
        assertEquals(setOf(0), rows[2].connectorAbove)
        assertEquals(emptySet(), rows[2].connectorBelow)
        assertTrue(rows[2].showDivider)
        assertEquals(listOf("root", "a", "other"), buildThreadLayout(thread, setOf("b", "missing")).map { it.post.id },
            "A hidden child's saved choice cannot bypass its collapsed parent")
    }

    @Test fun expandingOneSiblingKeepsOtherBranchesClosedAndOnlyVisibleRailsContinue() {
        val thread = thread(node("a", "root"), node("b", "a"), node("d", "b"),
            node("c", "a"), node("e", "c"), node("other", "root"), node("hidden", "other"))
        val rows = buildThreadLayout(thread, setOf("a", "b"))
        assertEquals(listOf("root", "a", "b", "d", "c", "other"), rows.map { it.post.id })
        val byId = rows.associateBy { it.post.id }
        assertEquals(setOf(0, 1), byId.getValue("b").connectorBelow)
        assertEquals(setOf(0, 1), byId.getValue("d").connectorAbove)
        assertEquals(setOf(0), byId.getValue("d").connectorBelow)
        assertEquals(setOf(0), byId.getValue("c").connectorAbove)
        assertEquals(emptySet(), byId.getValue("c").connectorBelow)
        assertTrue(byId.getValue("c").showDivider)
        assertFalse(byId.getValue("c").isExpanded)
        assertEquals(emptySet(), byId.getValue("other").connectorAbove)
        assertEquals(emptySet(), byId.getValue("other").connectorBelow)
    }

    @Test fun closingAndReopeningAParentRetainsItsChildExpansionChoice() {
        val thread = thread(node("a", "root"), node("b", "a"), node("c", "b"), node("other", "root"))
        val expandedIds = setOf("a", "b")
        val opened = buildThreadLayout(thread, expandedIds)
        val collapsedIds = expandedIds - "a"
        val closed = buildThreadLayout(thread, collapsedIds)
        assertEquals(listOf("root", "a", "other"), closed.map { it.post.id })
        assertTrue(closed[1].showDivider)
        assertEquals(emptySet(), closed[1].connectorBelow)
        assertEquals(setOf("b"), collapsedIds)
        val reopened = buildThreadLayout(thread, collapsedIds + "a")
        assertEquals(opened, reopened)
        assertTrue(reopened.single { it.post.id == "b" }.isExpanded)
    }

    @Test fun directCountsIgnoreDuplicatesDescendantsAndServerAggregateCounts() {
        val parent = node("a", "root").copy(engagement = PostEngagement(0, 999, 0, 0, 0))
        val child = node("b", "a")
        val thread = thread(parent, child, child.copy(content = PostContent.Text("duplicate")),
            node("grandchild", "b"), node("second", "a"), parent, node("root", isRoot = true))
        val rows = buildThreadLayout(thread, setOf("a", "second", "missing")).associateBy { it.post.id }
        assertEquals(1, rows.getValue("root").directReplyCount)
        assertEquals(2, rows.getValue("a").directReplyCount)
        assertEquals(1, rows.getValue("b").directReplyCount)
        assertEquals(0, rows.getValue("second").directReplyCount)
        assertFalse(rows.getValue("second").isExpanded, "A leaf cannot expose an empty collapse control")
    }

    @Test fun targetPathRevealsAncestorsWithoutOpeningTheTargetOrAnUnrelatedBranch() {
        val thread = thread(node("target", "b"), node("b", "a"), node("a", "root"),
            node("target-child", "target"), node("other", "root"), node("other-child", "other"))
        val path = expansionPath(thread, "target")
        assertEquals(setOf("a", "b"), path)
        val rows = buildThreadLayout(thread, path)
        assertEquals(listOf("root", "a", "b", "target", "other"), rows.map { it.post.id })
        assertFalse(rows.single { it.post.id == "target" }.isExpanded)
        assertEquals("b", rows.single { it.post.id == "target" }.parent?.id)
    }

    @Test fun targetPathHandlesTenThousandAncestorsWithoutRecursion() {
        val count = 10_000
        val comments = List(count) { index -> node("n$index", if (index == 0) "root" else "n${index - 1}") }
        val thread = PostThread(node("root", isRoot = true), comments.asReversed().toPersistentList())
        val path = expansionPath(thread, "n${count - 1}")
        assertEquals(count - 1, path.size)
        assertTrue("n0" in path)
        assertFalse("root" in path)
        assertFalse("n${count - 1}" in path)
        val rows = buildThreadLayout(thread, path)
        assertEquals(count + 1, rows.size)
        assertEquals("n${count - 1}", rows.last().post.id)
        assertEquals(2, rows.last().depth)
    }

    @Test fun targetPathUsesTheSameCycleCutAsLayoutAndNeverExpandsASelfReference() {
        val thread = thread(node("tail", "b"), node("a", "b"), node("b", "a"), node("self", "self"))
        assertEquals(emptySet(), expansionPath(thread, "a"))
        assertEquals(setOf("a"), expansionPath(thread, "b"))
        assertEquals(setOf("a", "b"), expansionPath(thread, "tail"))
        assertEquals(emptySet(), expansionPath(thread, "self"))
        val rows = buildThreadLayout(thread, expansionPath(thread, "tail"))
        assertEquals(listOf("root", "a", "b", "tail", "self"), rows.map { it.post.id })
        assertNull(rows[1].parent)
        assertEquals(1, rows[1].directReplyCount)
        assertEquals(1, rows[2].directReplyCount, "The removed cyclic edge must not inflate the loaded child count")
        assertEquals(0, rows.last().directReplyCount)
    }

    @Test fun orphanTargetPathStopsAtMissingParentAndKeepsTheActualAvailableParent() {
        val thread = thread(node("target", "orphan"), node("orphan", "deleted"), node("unrelated", "root"))
        assertEquals(setOf("orphan"), expansionPath(thread, "target"))
        assertEquals(emptySet(), expansionPath(thread, "orphan"))
        val rows = buildThreadLayout(thread, expansionPath(thread, "target"))
        assertEquals(listOf("root", "orphan", "target", "unrelated"), rows.map { it.post.id })
        assertNull(rows[1].parent)
        assertEquals("orphan", rows[2].parent?.id)
    }

    @Test fun questionAndRootNeedNoExpansionAndAnUnknownTargetCannotOpenAnything() {
        val question = node("question", "previous")
        val root = node("root", "question", isRoot = true).copy(question = question)
        val thread = PostThread(root,
            replies = persistentListOf(node("a", "root"), node("target", "a")),
            previous = persistentListOf(node("previous"), question))
        listOf("root", "question", "previous", "missing").forEach { assertEquals(emptySet(), expansionPath(thread, it)) }
        assertEquals(setOf("a"), expansionPath(thread, "target"))
        val rows = buildThreadLayout(thread)
        assertEquals(listOf("previous", "question", "root", "a"), rows.map { it.post.id })
        assertTrue(rows.take(3).all { it.isExpanded })
        assertFalse(rows.last().isExpanded)
    }

    @Test fun outOfOrderRepliesVisitParentsFirstAndKeepEachSiblingOrder() {
        val rows = layout(
            node("deep", "first"), node("second", "parent"), node("first", "parent"),
            node("parent", "root"), node("other", "root"),
        )
        assertEquals(listOf("root", "parent", "second", "first", "deep", "other"), rows.map { it.post.id })
        assertEquals(listOf(0, 0, 1, 1, 2, 0), rows.map { it.depth })
        assertEquals("parent", rows.single { it.post.id == "first" }.parent?.id)
        assertEquals("first", rows.single { it.post.id == "deep" }.parent?.id)
        assertEquals("root", rows.single { it.post.id == "parent" }.parent?.id)
    }

    @Test fun siblingsShareTheirParentRailWithoutPretendingToReplyToOneAnother() {
        val rows = layout(node("parent", "root"), node("first", "parent"), node("second", "parent"))
        val parent = rows[1]; val first = rows[2]; val second = rows[3]
        assertEquals(emptySet(), parent.connectorAbove)
        assertEquals(setOf(0), parent.connectorBelow)
        assertNull(parent.branchFromDepth)
        assertEquals(setOf(0), first.connectorAbove)
        assertEquals(setOf(0), first.connectorBelow)
        assertEquals(0, first.branchFromDepth)
        assertEquals(setOf(0), second.connectorAbove)
        assertEquals(emptySet(), second.connectorBelow)
        assertEquals(0, second.branchFromDepth)
        assertEquals("parent", first.parent?.id)
        assertEquals("parent", second.parent?.id)
        assertFalse(parent.showDivider); assertFalse(first.showDivider); assertTrue(second.showDivider)
    }

    @Test fun ancestorRailsContinueOnlyWhileThatAncestorHasLaterChildren() {
        val rows = layout(node("a", "root"), node("b", "a"), node("d", "b"), node("f", "d"), node("e", "b"), node("c", "a"))
            .associateBy { it.post.id }
        assertEquals(setOf(0, 1), rows.getValue("b").connectorBelow)
        assertEquals(setOf(0, 1, 2), rows.getValue("d").connectorBelow)
        val deep = rows.getValue("f")
        assertEquals(setOf(0, 1, 2), deep.connectorAbove)
        assertEquals(setOf(0, 1), deep.connectorBelow)
        assertEquals(2, deep.depth)
        assertEquals(2, deep.branchFromDepth)
        assertEquals("d", deep.parent?.id, "The visual depth cap must not replace the actual parent label")
        assertEquals(setOf(0, 1), rows.getValue("e").connectorAbove)
        assertEquals(setOf(0), rows.getValue("e").connectorBelow)
        assertEquals(setOf(0), rows.getValue("c").connectorAbove)
        assertEquals(emptySet(), rows.getValue("c").connectorBelow)
        assertTrue(rows.getValue("c").showDivider)
    }

    @Test fun theLastChildStopsItsParentRailAtTheElbowEvenWhenItHasDescendants() {
        val rows = layout(node("a", "root"), node("b", "a"), node("c", "b"))
        assertEquals(setOf(0), rows[2].connectorAbove)
        assertEquals(setOf(1), rows[2].connectorBelow)
        assertEquals(setOf(1), rows[3].connectorAbove)
        assertFalse(0 in rows[3].connectorAbove, "The completed grandparent branch must not continue down the child subtree")
    }

    @Test fun deepChainsAreIterativeAndKeepRealParentsAfterTheVisualDepthCap() {
        val count = 10_000
        val comments = List(count) { index -> node("n$index", if (index == 0) "root" else "n${index - 1}") }
        val rows = expandedAll(PostThread(node("root", isRoot = true), comments.asReversed().toPersistentList()))
        assertEquals(count + 1, rows.size)
        assertEquals("n0", rows[1].post.id)
        assertEquals("n${count - 1}", rows.last().post.id)
        assertEquals("n${count - 2}", rows.last().parent?.id)
        assertEquals(2, rows.last().depth)
        assertEquals(2, rows.last().branchFromDepth)
        assertEquals(setOf(2), rows.last().connectorAbove)
        assertEquals(emptySet(), rows.last().connectorBelow)
        assertTrue(rows.all { it.depth in 0..2 && it.connectorAbove.all { depth -> depth in 0..2 } && it.connectorBelow.all { depth -> depth in 0..2 } })
        assertEquals(2, rows.count { it.showDivider }, "Only canonical root and the final descendant close sections")
    }

    @Test fun unknownAndDeletedParentsStartIndependentBranchesWithoutInventedParents() {
        val rows = layout(node("child", "orphan"), node("orphan", "deleted-parent"), node("parentless"))
        assertEquals(listOf("root", "orphan", "child", "parentless"), rows.map { it.post.id })
        assertNull(rows[1].parent)
        assertEquals(0, rows[1].depth)
        assertNull(rows[1].branchFromDepth)
        assertEquals("orphan", rows[2].parent?.id)
        assertEquals(1, rows[2].depth)
        assertNull(rows[3].parent)
        assertTrue(rows[2].showDivider); assertTrue(rows[3].showDivider)
        assertFalse(rows.drop(1).any { it.isRoot }, "A parentless comment cannot become the canonical post")
    }

    @Test fun aCycleTailEncounteredFirstStillFollowsItsActualParent() {
        val rows = layout(node("tail", "b"), node("a", "b"), node("b", "a"))
        assertEquals(listOf("root", "a", "b", "tail"), rows.map { it.post.id })
        assertNull(rows[1].parent, "One cyclic edge is cut; no synthetic root relationship is assigned")
        assertEquals("a", rows[2].parent?.id)
        assertEquals("b", rows[3].parent?.id)
        assertEquals(listOf(0, 0, 1, 2), rows.map { it.depth })
        assertEquals(rows.size, rows.map { it.post.id }.toSet().size)
    }

    @Test fun largeCyclesAndSelfReferencesRecoverExactlyOnceWithoutRecursion() {
        val count = 4_000
        val cycle = List(count) { index -> node("c$index", if (index == 0) "c${count - 1}" else "c${index - 1}") }
        val rows = expandedAll(PostThread(node("root", isRoot = true), (listOf(node("self", "self")) + cycle).toPersistentList()))
        assertEquals(count + 2, rows.size)
        assertEquals(count + 2, rows.map { it.post.id }.toSet().size)
        assertNull(rows[1].parent)
        assertNull(rows[2].parent)
        assertEquals("c0", rows[2].post.id)
        assertEquals("c${count - 1}", rows.last().post.id)
        assertEquals(3, rows.count { it.showDivider })
    }

    @Test fun questionAndPreviousContextLeadOneCanonicalRootAndAreNotRepeatedAsComments() {
        val previous = node("previous")
        val question = node("question", "previous")
        val root = node("root", "question", isRoot = true).copy(question = question)
        val comment = node("comment", "root")
        val rows = expandedAll(PostThread(root,
            replies = persistentListOf(question, root.copy(content = PostContent.Text("duplicate root")), comment, comment.copy(content = PostContent.Text("duplicate comment"))),
            previous = persistentListOf(previous, question.copy(content = PostContent.Text("stale question")), previous, root)))
        assertEquals(listOf("previous", "question", "root", "comment"), rows.map { it.post.id })
        assertTrue(rows[0].isContext); assertTrue(rows[1].isContext)
        assertFalse(rows[2].isContext); assertTrue(rows[2].isRoot)
        assertSame(question, rows[1].post)
        assertSame(root, rows[2].post)
        assertSame(comment, rows[3].post)
        assertEquals("question", rows[2].parent?.id)
        assertEquals(emptySet(), rows[0].connectorAbove)
        assertEquals(setOf(0), rows[0].connectorBelow)
        assertEquals(setOf(0), rows[1].connectorAbove)
        assertEquals(setOf(0), rows[1].connectorBelow)
        assertEquals(setOf(0), rows[2].connectorAbove)
        assertEquals(emptySet(), rows[2].connectorBelow)
        assertEquals(emptySet(), rows[3].connectorAbove)
        assertTrue(rows.take(3).all { it.depth == 0 && it.branchFromDepth == null })
        assertEquals(listOf(false, false, true, true), rows.map { it.showDivider })
    }

    @Test fun anEmbeddedQuestionMissingFromPreviousIsInsertedBeforeTheRoot() {
        val question = node("question")
        val root = node("root", "question", isRoot = true).copy(question = question)
        val rows = expandedAll(PostThread(root, previous = persistentListOf(node("previous"))))
        assertEquals(listOf("previous", "question", "root"), rows.map { it.post.id })
        assertEquals(1, rows.count { it.isRoot })
        assertEquals(1, rows.count { it.showDivider })
    }

    @Test fun independentTopLevelBranchesHaveNoFalseConnectingRail() {
        val rows = layout(node("first", "root"), node("nested", "first"), node("second", "root"), node("third", "root"))
        assertEquals(listOf(true, false, true, true, true), rows.map { it.showDivider })
        assertEquals(emptySet(), rows[3].connectorAbove)
        assertEquals(emptySet(), rows[3].connectorBelow)
        assertEquals(emptySet(), rows[4].connectorAbove)
        assertNull(rows[3].branchFromDepth)
        assertNull(rows[4].branchFromDepth)
    }

    private fun layout(vararg replies: Post) = expandedAll(thread(*replies))
    private fun expandedAll(thread: PostThread) = buildThreadLayout(thread, thread.replies.map { it.id }.toSet())
    private fun thread(vararg replies: Post) = PostThread(node("root", isRoot = true), replies.toList().toPersistentList())
    private fun node(id: String, parent: String? = null, isRoot: Boolean = false) = Post(
        id = id, authorId = "author-$id", authorUsername = "user$id", authorFullname = null,
        authorAvatarUrl = null, authorIsVerified = false, createdAt = Instant.fromEpochMilliseconds(0),
        content = PostContent.Text(id), replyToId = parent, originalPostId = null, engagement = PostEngagement(0, 0, 0, 0, 0),
        viewerActions = ViewerActions(false, false, false, false), threadId = "thread", isRoot = isRoot,
    )
}
