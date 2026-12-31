package com.nextmove.chess

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.github.bhlangonijr.chesslib.Piece

@Composable
fun PhysicalBoardEditor(
    observed: Map<String, Piece>,
    onObservedChange: (Map<String, Piece>) -> Unit
) {
    var selected by remember {
        mutableStateOf<String?>(null)
    }

    LaunchedEffect(observed) {
        selected = null
    }

    Column {

        for (rank in 8 downTo 1) {

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {

                Text(
                    "$rank",
                    modifier = Modifier.width(18.dp)
                )

                for (file in 'a'..'h') {

                    val square = "$file$rank"

                    val piece = observed[square]
                        ?: Piece.NONE

                    val lightSquare =
                        (file - 'a' + rank) % 2 == 0

                    val background = if (lightSquare) {
                        Color(0xFFDFE3D5)
                    } else {
                        Color(0xFF789386)
                    }

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .aspectRatio(1f)
                            .background(background)
                            .border(
                                width = if (selected == square)
                                    3.dp else 0.dp,
                                color = if (selected == square)
                                    Color.Yellow else Color.Transparent
                            )
                            .clickable {

                                val from = selected

                                if (from == null) {

                                    if (piece != Piece.NONE) {
                                        selected = square
                                    }

                                } else if (from == square) {

                                    selected = null

                                } else {

                                    val movingPiece =
                                        observed[from] ?: Piece.NONE

                                    onObservedChange(
                                        observed + mapOf(
                                            from to Piece.NONE,
                                            square to movingPiece
                                        )
                                    )

                                    selected = null
                                }
                            },
                        contentAlignment = Alignment.Center
                    ) {

                        if (piece != Piece.NONE) {

                            val white =
                                piece.name.startsWith("WHITE_")

                            Box(
                                modifier = Modifier
                                    .fillMaxSize(0.8f)
                                    .background(
                                        if (white) Color.White
                                        else Color(0xFF263238),
                                        CircleShape
                                    ),
                                contentAlignment = Alignment.Center
                            ) {

                                Text(
                                    pieceSymbol(piece),
                                    fontSize = 25.sp,
                                    color = if (white) Color.Black
                                    else Color.White
                                )
                            }
                        }
                    }
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth()
        ) {
            Spacer(Modifier.width(18.dp))

            for (file in 'a'..'h') {
                Text(
                    file.toString(),
                    modifier = Modifier.weight(1f),
                    textAlign = TextAlign.Center
                )
            }
        }

        val selectedSquare = selected

        val selectedPiece =
            selectedSquare?.let { observed[it] }

        Text("Selected: ${selectedSquare ?: "None"}")

        OutlinedButton(
            enabled = selectedSquare != null,
            onClick = {
                selectedSquare?.let {
                    onObservedChange(
                        observed + (it to Piece.NONE)
                    )
                }
                selected = null
            }
        ) {
            Text("Remove selected piece")
        }

        // Simulate manually replacing a promoted pawn.
        if (
            selectedSquare != null &&
            (
                    selectedPiece == Piece.WHITE_PAWN ||
                            selectedPiece == Piece.BLACK_PAWN
                    )
        ) {
            val white = selectedPiece == Piece.WHITE_PAWN

            Row {

                val promotions = listOf(
                    "Q" to if (white)
                        Piece.WHITE_QUEEN else Piece.BLACK_QUEEN,
                    "R" to if (white)
                        Piece.WHITE_ROOK else Piece.BLACK_ROOK,
                    "B" to if (white)
                        Piece.WHITE_BISHOP else Piece.BLACK_BISHOP,
                    "N" to if (white)
                        Piece.WHITE_KNIGHT else Piece.BLACK_KNIGHT
                )

                promotions.forEach { (label, promoted) ->

                    TextButton(
                        onClick = {
                            onObservedChange(
                                observed +
                                        (selectedSquare to promoted)
                            )
                            selected = null
                        }
                    ) {
                        Text(label)
                    }
                }
            }
        }
    }
}

private fun pieceSymbol(piece: Piece): String {
    return when (piece) {

        Piece.WHITE_PAWN,
        Piece.BLACK_PAWN -> "♟"

        Piece.WHITE_KNIGHT,
        Piece.BLACK_KNIGHT -> "♞"

        Piece.WHITE_BISHOP,
        Piece.BLACK_BISHOP -> "♝"

        Piece.WHITE_ROOK,
        Piece.BLACK_ROOK -> "♜"

        Piece.WHITE_QUEEN,
        Piece.BLACK_QUEEN -> "♛"

        Piece.WHITE_KING,
        Piece.BLACK_KING -> "♚"

        else -> ""
    }
}