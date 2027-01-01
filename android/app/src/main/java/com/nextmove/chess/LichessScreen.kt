package com.nextmove.chess

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.collect
import com.github.bhlangonijr.chesslib.Piece

@Composable
fun LichessScreen(
    onBack: () -> Unit,
    hardwareConnected: Boolean,
    hardwarePressCount: Int,
    hardwareLastButton: String,
    onLcdMessage: (String, String) -> Unit
) {

    val context = LocalContext.current

    val client = remember { LichessClient() }
    val tokenStore = remember {
        TokenStore(context.applicationContext)
    }

    val scope = rememberCoroutineScope()

    var token by remember { mutableStateOf("") }
    var gameId by remember { mutableStateOf("") }

    var status by remember { mutableStateOf("Not authenticated") }
    var authenticated by remember { mutableStateOf(false) }
    var loading by remember { mutableStateOf(true) }

    var streaming by remember { mutableStateOf(false) }
    var streamJob by remember { mutableStateOf<Job?>(null) }

    var gameStatus by remember { mutableStateOf("No game") }
    var moves by remember { mutableStateOf("") }

    var myId by remember { mutableStateOf("") }
    var myColor by remember { mutableStateOf("") }

    var moveInput by remember { mutableStateOf("") }
    var moveStatus by remember { mutableStateOf("") }

    var submitting by remember { mutableStateOf(false) }

    var pendingMove by remember {
        mutableStateOf<Pair<Int, String>?>(null)
    }

    var physicalMode by remember {
        mutableStateOf(false)
    }

    var observed by remember {
        mutableStateOf<Map<String, Piece>>(
            PhysicalBoardEngine.expectedPosition("")
        )
    }

    var acknowledgedMoves by remember {
        mutableStateOf<String?>(null)
    }

    var physicalFeedback by remember {
        mutableStateOf("Synchronize the physical board.")
    }

    var physicalNotice by remember {
        mutableStateOf<Pair<String, String>?>(null)
    }

    fun officialHistory(): String {

        return moves.trim()
            .split(Regex("\\s+"))
            .filter { it.isNotBlank() }
            .joinToString(" ")
    }

    var handledHardwarePress by remember {
        mutableStateOf(hardwarePressCount)
    }
    fun canSubmitMove(): Boolean {

        val history = moves.split(" ").filter {
            it.isNotBlank()
        }

        val turn = if (history.size % 2 == 0) {
            "white"
        } else {
            "black"
        }

        return streaming &&
                gameStatus == "started" &&
                myColor.isNotEmpty() &&
                turn == myColor &&
                !submitting &&
                pendingMove == null &&
                moveInput.trim().matches(
                    Regex("[a-h][1-8][a-h][1-8][qrbn]?")
                )
    }

    fun submitSelectedMove() {

        if (!canSubmitMove()) return

        val requestedMove = moveInput.trim()

        val history = moves.split(" ").filter {
            it.isNotBlank()
        }

        pendingMove = Pair(
            history.size,
            requestedMove
        )

        submitting = true
        moveStatus = "Submitting..."

        scope.launch {

            try {

                val code = client.submitMove(
                    token.trim(),
                    gameId.trim(),
                    requestedMove
                )

                if (code in 200..299) {

                    moveInput = ""

                    if (pendingMove != null) {
                        moveStatus = "Waiting for confirmation..."
                    }

                } else if (code in 400..499 && code != 429) {

                    pendingMove = null
                    moveStatus = "Move rejected: HTTP $code"
                    if (physicalMode) {
                        physicalFeedback = "Lichess rejected the move. Check the board and try again."
                        physicalNotice = "MOVE REJECTED" to "Check phone"
                    }

                } else if (code == 429) {

                    moveStatus =
                        "Rate limited. Wait 60 seconds before reconnecting."

                } else if (pendingMove != null) {

                    moveStatus =
                        "Uncertain result. Check game and reconnect."
                }

            } catch (e: CancellationException) {

                throw e

            } catch (e: Exception) {

                if (pendingMove != null) {
                    moveStatus =
                        "Connection error. Check game and reconnect."
                }

            } finally {

                submitting = false
            }
        }
    }

    fun confirmPhysicalBoard() {

        if (
            !physicalMode ||
            !streaming ||
            gameStatus != "started" ||
            myColor.isBlank() ||
            submitting ||
            pendingMove != null
        ) {
            return
        }

        val expected =
            PhysicalBoardEngine.expectedPosition(moves)

        val history = officialHistory()

        // The physical board must first catch up
        // with the official game position.
        if (acknowledgedMoves != history) {

            if (observed == expected) {

                acknowledgedMoves = history

                physicalFeedback = "Board synchronized!"

                physicalNotice = null

            } else {

                val differences = expected.keys.filter {
                    expected[it] != observed[it]
                }

                physicalFeedback =
                    "Correct these squares: " +
                            differences.joinToString(", ")

                physicalNotice =
                    "BOARD MISMATCH" to "Check phone"
            }

            return
        }

        val moveList = history.split(" ")
            .filter { it.isNotBlank() }

        val turn = if (moveList.size % 2 == 0) {
            "white"
        } else {
            "black"
        }

        // Never submit moves during the opponent's turn.
        if (turn != myColor) {

            physicalFeedback = "Waiting for opponent."

            return
        }

        // Detect our own physical move.
        when (
            val result = PhysicalBoardEngine.detectMove(
                moves,
                observed
            )
        ) {

            is PhysicalBoardEngine.Result.Detected -> {

                physicalFeedback =
                    "Detected: ${result.move}"

                physicalNotice = null

                moveInput =
                    PhysicalBoardEngine.lichessUci(
                        moves,
                        result.move
                    )

                submitSelectedMove()
            }

            PhysicalBoardEngine.Result.NoChange -> {

                physicalFeedback = "No move detected."

                physicalNotice =
                    "NO CHANGE" to "Move a piece"
            }

            is PhysicalBoardEngine.Result.Mismatch -> {

                physicalFeedback =
                    "Invalid position. Changed squares: " +
                            result.changedSquares.joinToString(", ")

                physicalNotice =
                    "BOARD MISMATCH" to "Correct position"
            }

            is PhysicalBoardEngine.Result.Ambiguous -> {

                physicalFeedback = "Ambiguous position."

                physicalNotice =
                    "AMBIGUOUS MOVE" to "Check phone"
            }

            PhysicalBoardEngine.Result.InvalidObservation -> {

                physicalFeedback = "Invalid observation."

                physicalNotice =
                    "SCAN ERROR" to "Try again"
            }
        }
    }
    suspend fun authenticate() {

        loading = true
        authenticated = false
        status = "Authenticating..."

        try {
            val username = client.getAccount(token.trim())

            myId = username

            withContext(Dispatchers.IO) {
                tokenStore.save(token.trim())
            }

            authenticated = true
            status = "Authenticated as $username"

        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            status = "Authentication or storage failed"
        } finally {
            loading = false
        }
    }
    LaunchedEffect(hardwarePressCount) {

        if (hardwarePressCount != handledHardwarePress) {

            handledHardwarePress = hardwarePressCount

            if (
                hardwareConnected &&
                hardwareLastButton == "1"
            ) {

                if (physicalMode) {
                    confirmPhysicalBoard()
                } else {
                    submitSelectedMove()
                }
            }
        }
    }

    LaunchedEffect(
        hardwareConnected,
        streaming,
        gameStatus,
        myColor,
        moves,
        submitting,
        pendingMove,
        physicalMode,
        acknowledgedMoves,
        physicalNotice
    ) {
        if (!hardwareConnected) {
            return@LaunchedEffect
        }

        val history = moves.split(" ")
            .filter { it.isNotBlank() }

        val currentTurn = if (history.size % 2 == 0) {
            "white"
        } else {
            "black"
        }

        val gameFinished = gameStatus.lowercase() in setOf(
            "mate", "resign", "stalemate",
            "timeout", "outoftime", "draw",
            "aborted", "cheat", "nostart",
            "variantend", "unknownfinish"
        )

        val message = when {
            gameFinished -> {
                "GAME OVER" to gameStatus
            }

            !streaming -> {
                "NEXTMOVE" to "Connect a game"
            }

            myColor.isBlank() || gameStatus != "started" -> {
                "WAITING..." to "Loading game"
            }

            submitting -> {
                "SUBMITTING MOVE" to "Please wait"
            }

            pendingMove != null -> {
                "MOVE PENDING" to "Awaiting server"
            }

            physicalMode && physicalNotice != null -> {
                physicalNotice!!
            }

            physicalMode && acknowledgedMoves != officialHistory() -> {
                "SYNC BOARD" to (
                    if (acknowledgedMoves == null) {
                        "Match phone"
                    } else {
                        "Move: ${history.lastOrNull().orEmpty()}"
                    }
                )
            }

            currentTurn == myColor -> {
                "YOUR TURN" to (
                        if (history.isEmpty()) {
                            "Select a move"
                        } else {
                            "Opp: ${history.last()}"
                        }
                        )
            }

            else -> {
                "WAITING..." to "Opponent's turn"
            }
        }

        android.util.Log.d(
            "NextMoveLCD",
            "${message.first} | ${message.second}"
        )

        onLcdMessage(message.first, message.second)
    }
    // Automatically restore the saved token.
    LaunchedEffect(Unit) {

        val savedToken = withContext(Dispatchers.IO) {
            tokenStore.load()
        }

        if (savedToken != null) {
            token = savedToken
            authenticate()
        } else {
            loading = false
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .safeDrawingPadding()
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {

        Text(
            "Lichess",
            style = MaterialTheme.typography.headlineLarge
        )

        Text(status)

        Text(
            if (hardwareConnected) {
                "ESP32: Connected"
            } else {
                "ESP32: Disconnected"
            }
        )

        if (!authenticated) {

            OutlinedTextField(
                value = token,
                onValueChange = { token = it },
                label = { Text("Personal access token") },
                visualTransformation =
                    PasswordVisualTransformation(),
                enabled = !loading,
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            Button(
                enabled = !loading && token.isNotBlank(),
                onClick = {
                    scope.launch {
                        authenticate()
                    }
                }
            ) {
                Text("Authenticate and save")
            }

        } else {

            OutlinedButton(
                enabled = !streaming && !submitting,
                onClick = {
                    scope.launch {
                        withContext(Dispatchers.IO) {
                            tokenStore.clear()
                        }

                        authenticated = false
                        token = ""
                        status = "Logged out"
                    }
                }
            ) {
                Text("Log out")
            }

            HorizontalDivider()

            OutlinedTextField(
                value = gameId,
                onValueChange = { gameId = it },
                label = { Text("Game ID") },
                enabled = !streaming && !submitting,
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = androidx.compose.ui.Alignment.CenterVertically
            ) {
                Text("Physical board mode")
                Switch(
                    checked = physicalMode,
                    enabled = !streaming && !submitting,
                    onCheckedChange = {
                        physicalMode = it
                        acknowledgedMoves = null
                        physicalNotice = null
                        physicalFeedback = "Synchronize the physical board."
                        moveInput = ""
                        moveStatus = ""
                    }
                )
            }

            Button(
                enabled = !streaming && !submitting &&
                        gameId.trim().matches(
                            Regex("[a-zA-Z0-9]{8}")
                        ),
                onClick = {

                    streaming = true
                    moves = ""
                    myColor = ""
                    pendingMove = null
                    moveInput = ""
                    moveStatus = ""
                    acknowledgedMoves = null
                    physicalNotice = null
                    physicalFeedback = "Synchronize the physical board."
                    gameStatus = "Connecting..."

                    streamJob = scope.launch {

                        try {
                            client.streamGame(
                                token.trim(),
                                gameId.trim()
                            ).collect { event ->

                                when (event.optString("type")) {

                                    "gameFull" -> {

                                        val whiteId = event
                                            .getJSONObject("white")
                                            .optString("id")

                                        val blackId = event
                                            .getJSONObject("black")
                                            .optString("id")

                                        myColor = when {
                                            whiteId.equals(myId, ignoreCase = true) -> "white"
                                            blackId.equals(myId, ignoreCase = true) -> "black"
                                            else -> ""
                                        }

                                        val state = event.getJSONObject("state")

                                        moves = state.getString("moves")
                                        gameStatus = state.getString("status")
                                    }

                                    "gameState" -> {

                                        val updatedMoves = event.getString("moves")

                                        if (updatedMoves != moves) {
                                            moveInput = ""
                                            physicalNotice = null
                                            physicalFeedback = "Official position updated."
                                        }

                                        moves = updatedMoves
                                        gameStatus = event.getString("status")
                                    }
                                }

                                val history = moves.split(" ").filter {
                                    it.isNotBlank()
                                }

                                pendingMove?.let { (index, expectedMove) ->

                                    if (history.size > index) {

                                        val historyBeforeMove =
                                            history.take(index).joinToString(" ")

                                        val actual = PhysicalBoardEngine.standardUci(
                                            historyBeforeMove,
                                            history[index]
                                        )

                                        val requested = PhysicalBoardEngine.standardUci(
                                            historyBeforeMove,
                                            expectedMove
                                        )

                                        if (actual == requested) {

                                            moveStatus = "Move confirmed: $actual"

                                            if (physicalMode) {

                                                acknowledgedMoves = history
                                                    .take(index + 1)
                                                    .joinToString(" ")

                                                physicalFeedback =
                                                    "Your move confirmed by Lichess."

                                                physicalNotice = null
                                            }

                                        } else {

                                            moveStatus =
                                                "Server position changed. Review moves."

                                            if (physicalMode) {
                                                acknowledgedMoves = null
                                                physicalNotice = null
                                                physicalFeedback = "Server position changed. Synchronize the board again."
                                            }
                                        }

                                        pendingMove = null
                                    }
                                }
                            }

                            if (gameStatus in listOf(
                                    "started", "created", "Connecting..."
                                )
                            ) {
                                gameStatus = "Stream closed"
                            }

                        } catch (e: CancellationException) {
                            gameStatus = "Stopped"
                            throw e
                        } catch (e: Exception) {
                            gameStatus = "Stream error: ${e.message}"
                        } finally {
                            streaming = false
                        }
                    }
                }
            ) {
                Text("Connect to game")
            }

            OutlinedButton(
                enabled = streaming,
                onClick = { streamJob?.cancel() }
            ) {
                Text("Stop streaming")
            }

            HorizontalDivider()

            Text("Game status: $gameStatus")

            Text(
                "Moves:",
                style = MaterialTheme.typography.titleMedium
            )

            Text(moves.ifBlank { "No moves yet" })
            HorizontalDivider()

            val moveList = moves.split(" ").filter {
                it.isNotBlank()
            }

            val currentTurn = if (moveList.size % 2 == 0) {
                "white"
            } else {
                "black"
            }

            val isMyTurn = currentTurn == myColor

            Text("Playing as: $myColor")
            Text("Current turn: $currentTurn")

            if (myColor.isNotEmpty()) {

                ChessBoard(
                    moves = moves,
                    playerColor = myColor,

                    canMove = !physicalMode &&
                            streaming &&
                            gameStatus == "started" &&
                            isMyTurn &&
                            !submitting &&
                            pendingMove == null,

                    onMoveSelected = { move ->
                        moveInput = move
                    }
                )
            }

            if (!physicalMode) {
                OutlinedTextField(
                    value = moveInput,
                    onValueChange = { moveInput = it },
                    label = { Text("Move (e.g. e2e4)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Button(
                    enabled = canSubmitMove(),
                    onClick = { submitSelectedMove() }
                ) {
                    Text("Submit move")
                }
            } else if (myColor.isNotEmpty()) {

                HorizontalDivider()

                Text(
                    "Simulated physical board",
                    style = MaterialTheme.typography.titleMedium
                )

                val canEditPhysicalBoard =
                    streaming &&
                        gameStatus == "started" &&
                        !submitting &&
                        pendingMove == null

                // Guard changes here so this also works with the original
                // PhysicalBoardEditor (without an enabled parameter).
                PhysicalBoardEditor(
                    observed = observed,
                    onObservedChange = { updatedBoard ->
                        if (streaming && gameStatus == "started" &&
                            !submitting && pendingMove == null
                        ) {
                            observed = updatedBoard
                            physicalNotice = null
                            physicalFeedback = "Board changed. Press confirm."
                        }
                    }
                )

                if (!canEditPhysicalBoard) {
                    Text("Board changes are paused.")
                }

                Button(
                    enabled = canEditPhysicalBoard,
                    onClick = { confirmPhysicalBoard() }
                ) {
                    Text("Confirm physical board")
                }

                OutlinedButton(
                    enabled = canEditPhysicalBoard,
                    onClick = {
                        observed = PhysicalBoardEngine.expectedPosition(moves)
                        physicalNotice = null
                        physicalFeedback = "Board copied. Press confirm."
                    }
                ) {
                    Text("Copy official position (debug)")
                }

                Text(physicalFeedback)
            }

            Text(moveStatus)
        }

        OutlinedButton(onClick = onBack) {
            Text("Back")
        }
    }
}