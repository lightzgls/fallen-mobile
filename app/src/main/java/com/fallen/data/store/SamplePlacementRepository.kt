package com.fallen.data.store

import com.fallen.domain.model.CefrLevel
import com.fallen.domain.model.PlacementQuestion
import com.fallen.domain.model.PlacementSkill
import com.fallen.domain.model.PlacementTestPack
import com.fallen.domain.model.PlacementThresholds
import com.fallen.domain.port.PlacementRepository

internal class SamplePlacementRepository : PlacementRepository {
    override fun loadTest(): PlacementTestPack = PlacementTestPack(
        version = "sample-v1",
        estimatedMinutes = 10,
        thresholds = PlacementThresholds(),
        questions = listOf(
            PlacementQuestion(
                id = "v-a1",
                skill = PlacementSkill.VOCABULARY_IN_CONTEXT,
                prompt = "Excuse me, where is the nearest ____? I need to catch a train.",
                options = listOf("station", "kitchen", "pillow", "spoon"),
                correctIndex = 0,
                targetLevel = CefrLevel.A1,
            ),
            PlacementQuestion(
                id = "v-a2",
                skill = PlacementSkill.VOCABULARY_IN_CONTEXT,
                prompt = "Could you please ____ the meeting to Friday afternoon? I am traveling tomorrow.",
                options = listOf("arrive", "postpone", "borrow", "wear"),
                correctIndex = 1,
                targetLevel = CefrLevel.A2,
            ),
            PlacementQuestion(
                id = "v-b1",
                skill = PlacementSkill.VOCABULARY_IN_CONTEXT,
                prompt = "Even though the instructions were complex, she managed to ____ the new software quickly.",
                options = listOf("hesitate", "complain", "master", "refuse"),
                correctIndex = 2,
                targetLevel = CefrLevel.B1,
            ),
            PlacementQuestion(
                id = "r-a1",
                skill = PlacementSkill.READING,
                passage = "Minh works at a small coffee shop near the park. Every morning, he opens the shop at 7:00 and greets regular customers with a smile.",
                prompt = "What time does Minh open the coffee shop?",
                options = listOf("6:30", "7:00", "7:30", "8:00"),
                correctIndex = 1,
                targetLevel = CefrLevel.A1,
            ),
            PlacementQuestion(
                id = "r-a2",
                skill = PlacementSkill.READING,
                passage = "Last weekend, Lan visited Da Lat with her friends. Because it rained on Saturday, they spent the afternoon at an indoor market instead of hiking.",
                prompt = "Why didn't Lan and her friends go hiking on Saturday?",
                options = listOf(
                    "The market was closed",
                    "They missed the bus",
                    "The weather was rainy",
                    "They were too tired",
                ),
                correctIndex = 2,
                targetLevel = CefrLevel.A2,
            ),
            PlacementQuestion(
                id = "r-b1",
                skill = PlacementSkill.READING,
                passage = "Remote work gives employees greater flexibility over their schedules, yet many teams still hold weekly video calls to keep projects aligned and maintain clear communication.",
                prompt = "According to the passage, why do remote teams hold weekly video calls?",
                options = listOf(
                    "To reduce working hours",
                    "To keep work coordinated and communicate clearly",
                    "To replace all written messages",
                    "To monitor employees' lunch breaks",
                ),
                correctIndex = 1,
                targetLevel = CefrLevel.B1,
            ),
            PlacementQuestion(
                id = "l-a1",
                skill = PlacementSkill.LISTENING,
                audioText = "I would like a cup of hot tea and a cheese sandwich, please.",
                prompt = "What does the speaker want to order?",
                options = listOf(
                    "Coffee and cake",
                    "Hot tea and a cheese sandwich",
                    "Cold water and fruit",
                    "Orange juice and bread",
                ),
                correctIndex = 1,
                targetLevel = CefrLevel.A1,
            ),
            PlacementQuestion(
                id = "l-a2",
                skill = PlacementSkill.LISTENING,
                audioText = "Attention passengers, the train to Da Nang will depart from platform four in ten minutes.",
                prompt = "Where should passengers go for the train to Da Nang?",
                options = listOf("Platform two", "Gate ten", "Platform four", "Exit one"),
                correctIndex = 2,
                targetLevel = CefrLevel.A2,
            ),
            PlacementQuestion(
                id = "l-b1",
                skill = PlacementSkill.LISTENING,
                audioText = "Before submitting your presentation, remember to check the charts so the figures match our latest quarterly report.",
                prompt = "What does the speaker advise before submitting the presentation?",
                options = listOf(
                    "Verify the numbers on the charts",
                    "Rewrite the introduction",
                    "Cancel the quarterly meeting",
                    "Send the slides without checking",
                ),
                correctIndex = 0,
                targetLevel = CefrLevel.B1,
            ),
        ),
    )
}
