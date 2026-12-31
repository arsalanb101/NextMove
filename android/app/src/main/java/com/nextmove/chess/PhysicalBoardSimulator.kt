package com.nextmove.chess

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

@Composable
fun PhysicalBoardSimulator(
    onBack: () -> Unit,
    hardwareConnected: Boolean,
    hardwarePressCount: Int,
    hardwareLastButton: String,
    onLcdMessage: (String, String) -> Unit
) {

    var history by remember {
        mutableStateOf("")
    }

    var observed by remember {
        mutableStateOf(
            PhysicalBoardEngine.expectedPosition("")
        )
    }

    var feedback by remember {
        mutableStateOf("Move a piece and confirm.")
    }

    var lcdTop by remember {
        mutableStateOf("BOARD SIMULATOR")
    }

    var lcdBottom by remember {
        mutableStateOf("Move a piece")
    }

    var handledPress by remember {
        mutableStateOf(hardwarePressCount)
    }

    fun confirmMove() {

        val result = PhysicalBoardEngine.detectMove(
            history,
            observed
        )

        when (result) {

            is PhysicalBoardEngine.Result.Detected -> {

                history = listOf(history, result.move)
                    .filter { it.isNotBlank() }
                    .joinToString(" ")

                feedback = "Valid move detected: ${result.move}"

                lcdTop = "MOVE DETECTED"
                lcdBottom = result.move
            }

            PhysicalBoardEngine.Result.NoChange -> {

                feedback = "No board change detected."

                lcdTop = "NO CHANGE"
                lcdBottom = "Move a piece"
            }

            is PhysicalBoardEngine.Result.Mismatch -> {

                feedback =
                    "Invalid position. Changed squares: " +
                            result.changedSquares.joinToString(", ")

                lcdTop = "BOARD MISMATCH"
                lcdBottom = "Check phone"
            }

            is PhysicalBoardEngine.Result.Ambiguous -> {

                feedback =
                    "Ambiguous move: " +
                            result.possibleMoves.joinToString(", ")

                lcdTop = "AMBIGUOUS MOVE"
                lcdBottom = "Check phone"
            }

            PhysicalBoardEngine.Result.InvalidObservation -> {

                feedback = "Incomplete board observation."

                lcdTop = "SCAN ERROR"
                lcdBottom = "Try again"
            }
        }
    }

    LaunchedEffect(hardwarePressCount) {

        if (hardwarePressCount != handledPress) {

            handledPress = hardwarePressCount

            if (
                hardwareConnected &&
                hardwareLastButton == "1"
            ) {
                confirmMove()
            }
        }
    }

    LaunchedEffect(
        hardwareConnected,
        lcdTop,
        lcdBottom
    ) {
        if (hardwareConnected) {
            onLcdMessage(lcdTop, lcdBottom)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .safeDrawingPadding()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),

        verticalArrangement =
            Arrangement.spacedBy(12.dp)
    ) {

        Text(
            "Physical Board Simulator",
            style = MaterialTheme.typography.headlineSmall
        )

        Text(
            if (hardwareConnected)
                "ESP32 connected"
            else
                "ESP32 disconnected"
        )

        Text(
            "Turn: " + if (
                history.split(" ")
                    .count { it.isNotBlank() } % 2 == 0
            ) "White" else "Black"
        )

        PhysicalBoardEditor(
            observed = observed,
            onObservedChange = {

                observed = it

                feedback = "Board edited. Press confirm."

                lcdTop = "BOARD CHANGED"
                lcdBottom = "Press confirm"
            }
        )

        Button(
            onClick = { confirmMove() }
        ) {
            Text("Confirm physical move")
        }

        Text(feedback)

        Text("Move history:")

        Text(history.ifBlank { "No moves yet" })

        OutlinedButton(
            onClick = {

                observed =
                    PhysicalBoardEngine.expectedPosition(history)

                feedback = "Board restored."

                lcdTop = "BOARD RESTORED"
                lcdBottom = "Move a piece"
            }
        ) {
            Text("Restore expected position")
        }

        OutlinedButton(
            onClick = {

                history = ""

                observed =
                    PhysicalBoardEngine.expectedPosition("")

                feedback = "New game started."

                lcdTop = "NEW GAME"
                lcdBottom = "White to move"
            }
        ) {
            Text("Reset game")
        }

        OutlinedButton(onClick = onBack) {
            Text("Back")
        }
    }
}