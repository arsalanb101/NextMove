package com.nextmove.chess

import com.github.bhlangonijr.chesslib.Board
import com.github.bhlangonijr.chesslib.Piece
import com.github.bhlangonijr.chesslib.Square
import com.github.bhlangonijr.chesslib.move.Move

object ChessPosition {

    fun fromMoves(moves: String): Map<String, Piece> {

        val board = Board()

        val history = moves.trim().split(" ").filter {
            it.isNotBlank()
        }

        for (rawMove in history) {

            val source = Square.valueOf(
                rawMove.take(2).uppercase()
            )

            val piece = board.getPiece(source)

            // Normalize Lichess castling notation.
            val uci =
                if (
                    piece == Piece.WHITE_KING ||
                    piece == Piece.BLACK_KING
                ) {
                    when (rawMove) {
                        "e1h1" -> "e1g1"
                        "e1a1" -> "e1c1"
                        "e8h8" -> "e8g8"
                        "e8a8" -> "e8c8"
                        else -> rawMove
                    }
                } else {
                    rawMove
                }

            val move = Move(uci, board.sideToMove)

            require(board.legalMoves().contains(move)) {
                "Cannot replay move: $rawMove"
            }

            require(board.doMove(move, true)) {
                "Move replay failed: $rawMove"
            }
        }

        val position = mutableMapOf<String, Piece>()

        for (file in 'a'..'h') {
            for (rank in 1..8) {

                val coordinate = "$file$rank"

                val square = Square.valueOf(
                    coordinate.uppercase()
                )

                position[coordinate] = board.getPiece(square)
            }
        }

        return position
    }
}