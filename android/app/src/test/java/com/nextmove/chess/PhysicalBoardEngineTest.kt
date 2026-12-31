package com.nextmove.chess

import com.github.bhlangonijr.chesslib.Piece
import org.junit.Assert.assertEquals
import org.junit.Test

class PhysicalBoardEngineTest {

    @Test
    fun normalPawnMove() {

        val observed =
            PhysicalBoardEngine.expectedPosition("")
                .toMutableMap()

        observed["e2"] = Piece.NONE
        observed["e4"] = Piece.WHITE_PAWN

        assertEquals(
            PhysicalBoardEngine.Result.Detected("e2e4"),
            PhysicalBoardEngine.detectMove("", observed)
        )
    }

    @Test
    fun noChange() {

        val observed =
            PhysicalBoardEngine.expectedPosition("")

        assertEquals(
            PhysicalBoardEngine.Result.NoChange,
            PhysicalBoardEngine.detectMove("", observed)
        )
    }

    @Test
    fun illegalMove() {

        val observed =
            PhysicalBoardEngine.expectedPosition("")
                .toMutableMap()

        observed["e2"] = Piece.NONE
        observed["e5"] = Piece.WHITE_PAWN

        val result =
            PhysicalBoardEngine.detectMove("", observed)

        assertEquals(
            true,
            result is PhysicalBoardEngine.Result.Mismatch
        )
    }

    @Test
    fun capture() {

        val history = "e2e4 d7d5"

        val observed =
            PhysicalBoardEngine.expectedPosition(history)
                .toMutableMap()

        observed["e4"] = Piece.NONE
        observed["d5"] = Piece.WHITE_PAWN

        assertEquals(
            PhysicalBoardEngine.Result.Detected("e4d5"),
            PhysicalBoardEngine.detectMove(history, observed)
        )
    }

    @Test
    fun castling() {

        val history =
            "e2e4 e7e5 g1f3 b8c6 f1c4 g8f6"

        val observed =
            PhysicalBoardEngine.expectedPosition(history)
                .toMutableMap()

        observed["e1"] = Piece.NONE
        observed["h1"] = Piece.NONE
        observed["g1"] = Piece.WHITE_KING
        observed["f1"] = Piece.WHITE_ROOK

        assertEquals(
            PhysicalBoardEngine.Result.Detected("e1g1"),
            PhysicalBoardEngine.detectMove(history, observed)
        )
    }

    @Test
    fun enPassant() {

        val history = "e2e4 a7a6 e4e5 d7d5"

        val observed =
            PhysicalBoardEngine.expectedPosition(history)
                .toMutableMap()

        observed["e5"] = Piece.NONE
        observed["d5"] = Piece.NONE
        observed["d6"] = Piece.WHITE_PAWN

        assertEquals(
            PhysicalBoardEngine.Result.Detected("e5d6"),
            PhysicalBoardEngine.detectMove(history, observed)
        )
    }

    @Test
    fun promotion() {

        val history =
            "a2a4 h7h5 a4a5 h5h4 a5a6 h4h3 a6b7 h3g2"

        val observed =
            PhysicalBoardEngine.expectedPosition(history)
                .toMutableMap()

        observed["b7"] = Piece.NONE
        observed["a8"] = Piece.WHITE_KNIGHT

        assertEquals(
            PhysicalBoardEngine.Result.Detected("b7a8n"),
            PhysicalBoardEngine.detectMove(history, observed)
        )
    }

    @Test
    fun incompleteObservation() {

        assertEquals(
            PhysicalBoardEngine.Result.InvalidObservation,
            PhysicalBoardEngine.detectMove("", emptyMap())
        )
    }
}