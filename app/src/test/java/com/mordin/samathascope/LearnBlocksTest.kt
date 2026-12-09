package com.mordin.samathascope

import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import org.junit.Test

/** Learn's bodies are plain strings; paragraphs that start with "• " become one real list. */
class LearnBlocksTest {

  @Test
  fun paragraphsAndBullets_splitIntoBlocks() {
    val text = "One paragraph.\n\n• First: one\n\n• Second: two\n\nAfter the list."
    assertThat(learnBlocks(text)).containsExactly(
      LearnBlock.Paragraph("One paragraph."),
      LearnBlock.Items(listOf("First: one", "Second: two")),
      LearnBlock.Paragraph("After the list."),
    ).inOrder()
  }

  @Test
  fun twoListsApart_stayTwoLists() {
    val blocks = learnBlocks("• a\n\n• b\n\nBetween.\n\n• c")
    assertThat(blocks).containsExactly(
      LearnBlock.Items(listOf("a", "b")),
      LearnBlock.Paragraph("Between."),
      LearnBlock.Items(listOf("c")),
    ).inOrder()
  }

  @Test
  fun blankParagraphs_areDropped() {
    assertThat(learnBlocks("\n\nOnly this.\n\n\n\n")).containsExactly(LearnBlock.Paragraph("Only this."))
  }

  @Test
  fun everyLearnBody_withBullets_hasNoBulletLeftInAParagraph() {
    StringsXml.values.keys.filter { it.startsWith("learn_") && it.endsWith("_body") }.forEach { name ->
      learnBlocks(StringsXml.shown(name)).filterIsInstance<LearnBlock.Paragraph>().forEach {
        assertWithMessage("$name has a bullet inside a paragraph: \"${it.text}\"").that(it.text).doesNotContain("•")
      }
    }
  }
}
