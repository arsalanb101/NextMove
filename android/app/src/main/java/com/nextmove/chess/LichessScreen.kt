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

@Composable
fun LichessScreen(onBack: () -> Unit) {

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
                enabled = !streaming,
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
                enabled = !streaming,
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            Button(
                enabled = !streaming &&
                        gameId.trim().matches(
                            Regex("[a-zA-Z0-9]{8}")
                        ),
                onClick = {

                    streaming = true
                    moves = ""
                    myColor = ""
                    pendingMove = null
                    moveStatus = ""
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

                                        moves = event.getString("moves")
                                        gameStatus = event.getString("status")
                                    }
                                }

                                val history = moves.split(" ").filter {
                                    it.isNotBlank()
                                }

                                pendingMove?.let { (index, expectedMove) ->

                                    if (history.size > index) {

                                        moveStatus = if (history[index] == expectedMove) {
                                            "Move confirmed: $expectedMove"
                                        } else {
                                            "Server position changed. Review moves."
                                        }

                                        pendingMove = null
                                    }
                                }
                            }

                            gameStatus = "Stream closed"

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

                    canMove = streaming &&
                            gameStatus == "started" &&
                            isMyTurn &&
                            !submitting &&
                            pendingMove == null,

                    onMoveSelected = { move ->
                        moveInput = move
                    }
                )
            }

            OutlinedTextField(
                value = moveInput,
                onValueChange = { moveInput = it },
                label = { Text("Move (e.g. e2e4)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            Button(
                enabled = streaming &&
                        gameStatus == "started" &&
                        myColor.isNotEmpty() &&
                        isMyTurn &&
                        !submitting &&
                        pendingMove == null &&
                        moveInput.trim().matches(
                            Regex("[a-h][1-8][a-h][1-8][qrbn]?")
                        ),

                onClick = {

                    val requestedMove = moveInput.trim()

                    pendingMove = Pair(
                        moveList.size,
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

                            } else {

                                if (pendingMove != null) {
                                    moveStatus =
                                        "Uncertain result. Check game and reconnect."
                                }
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
            ) {
                Text("Submit move")
            }

            Text(moveStatus)
        }

        OutlinedButton(onClick = onBack) {
            Text("Back")
        }
    }
}