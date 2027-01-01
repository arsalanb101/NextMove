package com.nextmove.chess

import com.github.bhlangonijr.chesslib.Board
import com.github.bhlangonijr.chesslib.Piece
import com.github.bhlangonijr.chesslib.Square
import com.github.bhlangonijr.chesslib.move.Move
import java.util.Locale

object PhysicalBoardEngine {

    sealed class Result {
        object NoChange : Result()

        data class Detected(
            val move: String
        ) : Result()

        data class Mismatch(
            val changedSquares: List<String>
        ) : Result()

        data class Ambiguous(
            val possibleMoves: List<String>
        ) : Result()

        object InvalidObservation : Result()
    }

    private val squares = (1..8).flatMap { rank ->
        ('a'..'h').map { file ->
            "$file$rank"
        }
    }

    fun standardUci(
        moves: String,
        uci: String
    ): String {
        return normalizeCastling(
            reconstruct(moves),
            uci
        )
    }

    fun lichessUci(
        moves: String,
        uci: String
    ): String {

        val board = reconstruct(moves)

        val origin = Square.valueOf(
            uci.substring(0, 2).uppercase(Locale.ROOT)
        )

        val piece = board.getPiece(origin)

        if (
            piece != Piece.WHITE_KING &&
            piece != Piece.BLACK_KING
        ) {
            return uci
        }

        return when (uci) {
            "e1g1" -> "e1h1"
            "e1c1" -> "e1a1"
            "e8g8" -> "e8h8"
            "e8c8" -> "e8a8"
            else -> uci
        }
    }

    private fun normalizeCastling(
        board: Board,
        uci: String
    ): String {

        val origin = Square.valueOf(
            uci.substring(0, 2).uppercase(Locale.ROOT)
        )

        val piece = board.getPiece(origin)

        if (piece != Piece.WHITE_KING &&
            piece != Piece.BLACK_KING
        ) {
            return uci
        }

        return when (uci) {
            "e1h1" -> "e1g1"
            "e1a1" -> "e1c1"
            "e8h8" -> "e8g8"
            "e8a8" -> "e8c8"
            else -> uci
        }
    }

    private fun reconstruct(moves: String): Board {

        val board = Board()

        val history = moves.trim()
            .split(Regex("\\s+"))
            .filter { it.isNotBlank() }

        for (uci in history) {

            require(
                uci.matches(
                    Regex("[a-h][1-8][a-h][1-8][qrbn]?")
                )
            ) {
                "Invalid move notation: $uci"
            }

            val normalized = normalizeCastling(board, uci)

            val move = Move(
                normalized,
                board.sideToMove
            )

            require(move in board.legalMoves()) {
                "Illegal move in history: $uci"
            }

            check(board.doMove(move, true))
        }

        return board
    }

    private fun snapshot(
        board: Board
    ): Map<String, Piece> {

        return squares.associateWith { name ->

            val square = Square.valueOf(
                name.uppercase(Locale.ROOT)
            )

            board.getPiece(square)
        }
    }

    fun expectedPosition(
        moves: String
    ): Map<String, Piece> {

        return snapshot(reconstruct(moves))
    }

    fun detectMove(
        moves: String,
        observed: Map<String, Piece>
    ): Result {

        // An observation must explicitly contain all 64 squares.
        if (observed.keys != squares.toSet()) {
            return Result.InvalidObservation
        }

        val board = reconstruct(moves)

        val expected = snapshot(board)

        if (expected == observed) {
            return Result.NoChange
        }

        val matches = mutableListOf<String>()

        val legalMoves = board.legalMoves().toList()

        for (move in legalMoves) {

            check(board.doMove(move, true))

            try {

                if (snapshot(board) == observed) {
                    matches.add(move.toString())
                }

            } finally {
                board.undoMove()
            }
        }

        return when (matches.size) {

            0 -> Result.Mismatch(
                squares.filter {
                    expected[it] != observed[it]
                }
            )

            1 -> Result.Detected(matches.first())

            else -> Result.Ambiguous(matches)
        }
    }
}