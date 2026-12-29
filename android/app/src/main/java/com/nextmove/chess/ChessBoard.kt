package com.nextmove.chess

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.github.bhlangonijr.chesslib.Piece

private fun pieceIcon(piece: Piece): String {
    return when (piece) {
        Piece.WHITE_KING, Piece.BLACK_KING -> "♚"
        Piece.WHITE_QUEEN, Piece.BLACK_QUEEN -> "♛"
        Piece.WHITE_ROOK, Piece.BLACK_ROOK -> "♜"
        Piece.WHITE_BISHOP, Piece.BLACK_BISHOP -> "♝"
        Piece.WHITE_KNIGHT, Piece.BLACK_KNIGHT -> "♞"
        Piece.WHITE_PAWN, Piece.BLACK_PAWN -> "♟"
        else -> ""
    }
}

@Composable
fun ChessBoard(
    moves: String,
    playerColor: String,
    canMove: Boolean,
    onMoveSelected: (String) -> Unit
) {

    val result = remember(moves) {
        runCatching {
            ChessPosition.fromMoves(moves)
        }
    }

    val position = result.getOrNull()

    if (position == null) {
        Text("Unable to reconstruct the board.")
        return
    }

    var selected by remember(moves, playerColor) {
        mutableStateOf<String?>(null)
    }

    var promotion by remember(moves) {
        mutableStateOf<String?>(null)
    }

    val flipped = playerColor == "black"

    val files = if (flipped) 'h' downTo 'a' else 'a'..'h'
    val ranks = if (flipped) 1..8 else 8 downTo 1

    val lightSquare = Color(0xFFDCE4E5)
    val darkSquare = Color(0xFF577C83)
    val selectedColor = Color(0xFFE5B657)

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(1f)
    ) {

        val pieceSize = (maxWidth.value / 8f * 0.78f).sp

        Column(modifier = Modifier.fillMaxSize()) {

            for (rank in ranks) {

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                ) {

                    for (file in files) {

                        val square = "$file$rank"

                        val piece = position[square] ?: Piece.NONE

                        val dark = (
                                (file - 'a') + rank - 1
                                ) % 2 == 0

                        val whitePiece =
                            piece.name.startsWith("WHITE_")

                        val ownPiece =
                            piece != Piece.NONE &&
                                    piece.name.startsWith(
                                        playerColor.uppercase() + "_"
                                    )

                        val background = when {
                            selected == square -> selectedColor
                            dark -> darkSquare
                            else -> lightSquare
                        }

                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .background(background)
                                .clickable(enabled = canMove) {

                                    val origin = selected

                                    if (origin == square) {

                                        selected = null

                                    } else if (ownPiece) {

                                        selected = square

                                    } else if (origin != null) {

                                        val movingPiece =
                                            position[origin]

                                        var move = origin + square

                                        val pawnPromotion =
                                            (movingPiece ==
                                                    Piece.WHITE_PAWN &&
                                                    rank == 8) ||
                                                    (movingPiece ==
                                                            Piece.BLACK_PAWN &&
                                                            rank == 1)

                                        // Handle castling notation
                                        if (
                                            movingPiece ==
                                            Piece.WHITE_KING ||
                                            movingPiece ==
                                            Piece.BLACK_KING
                                        ) {
                                            move = when (move) {
                                                "e1g1" -> "e1h1"
                                                "e1c1" -> "e1a1"
                                                "e8g8" -> "e8h8"
                                                "e8c8" -> "e8a8"
                                                else -> move
                                            }
                                        }

                                        selected = null

                                        if (pawnPromotion) {
                                            promotion = move
                                        } else {
                                            onMoveSelected(move)
                                        }
                                    }
                                },
                            contentAlignment = Alignment.Center
                        ) {

                            Text(
                                text = pieceIcon(piece),
                                style = TextStyle(
                                    fontSize = pieceSize,

                                    color = if (whitePiece)
                                        Color(0xFFFFF9E9)
                                    else
                                        Color(0xFF192629),

                                    shadow = if (whitePiece)
                                        Shadow(
                                            color = Color.Black,
                                            offset = Offset(1f, 1f),
                                            blurRadius = 2f
                                        )
                                    else
                                        null
                                )
                            )

                            if (file == files.first) {
                                Text(
                                    text = rank.toString(),
                                    fontSize = 9.sp,
                                    color = if (dark)
                                        Color.White
                                    else
                                        Color.DarkGray,
                                    modifier = Modifier
                                        .align(Alignment.TopStart)
                                        .padding(2.dp)
                                )
                            }

                            if (rank == ranks.last) {
                                Text(
                                    text = file.toString(),
                                    fontSize = 9.sp,
                                    color = if (dark)
                                        Color.White
                                    else
                                        Color.DarkGray,
                                    modifier = Modifier
                                        .align(Alignment.BottomEnd)
                                        .padding(2.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    // Pawn promotion dialog
    promotion?.let { move ->

        AlertDialog(
            onDismissRequest = { promotion = null },

            title = {
                Text("Promote pawn")
            },

            text = {
                Row {
                    for (piece in listOf('q', 'r', 'b', 'n')) {
                        TextButton(
                            onClick = {
                                onMoveSelected(move + piece)
                                promotion = null
                            }
                        ) {
                            Text(piece.uppercaseChar().toString())
                        }
                    }
                }
            },

            confirmButton = {}
        )
    }
}