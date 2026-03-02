package cub.sdt.cads.student

import cub.sdt.cads.common.*
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.Assertions.*

class FixedSetterTests {

    @Test
    fun testClaimBombSuccess() {
        val config = GameConfig(3, 3, 1)
        val bombs = BombList(listOf(Pos(1, 1)))
        val setter = FixedSetter(config, bombs)
        
        val response = setter.claimBomb(Pos(1, 1))
        assertTrue(response is IsBombResponse.Confirmed)
    }

    @Test
    fun testClaimBombFailure() {
        val config = GameConfig(3, 3, 1)
        val bombs = BombList(listOf(Pos(1, 1)))
        val setter = FixedSetter(config, bombs)
        
        val response = setter.claimBomb(Pos(0, 0))
        assertTrue(response is IsBombResponse.Denied)
        assertEquals(bombs, (response as IsBombResponse.Denied).bombs)
    }

    @Test
    fun testClaimSafeSuccess() {
        val config = GameConfig(3, 3, 1)
        val bombs = BombList(listOf(Pos(1, 1)))
        val setter = FixedSetter(config, bombs)
        
        val response = setter.claimSafe(Pos(0, 0))
        assertTrue(response is IsSafeResponse.Confirmed)
        assertEquals(CellState.Safe(1), (response as IsSafeResponse.Confirmed).state)
    }

    @Test
    fun testClaimSafeFailure() {
        val config = GameConfig(3, 3, 1)
        val bombs = BombList(listOf(Pos(1, 1)))
        val setter = FixedSetter(config, bombs)
        
        val response = setter.claimSafe(Pos(1, 1))
        assertTrue(response is IsSafeResponse.Denied)
        assertEquals(bombs, (response as IsSafeResponse.Denied).bombs)
    }

    @Test
    fun testClaimNoLegal() {
        val config = GameConfig(3, 3, 1)
        val bombs = BombList(listOf(Pos(1, 1)))
        val setter = FixedSetter(config, bombs)
        
        val response = setter.claimNoLegal()
        assertEquals(bombs, response.bombs)
    }

    @Test
    fun testClaimInsufficientInfo() {
        val config = GameConfig(2, 2, 1)
        val bombs = BombList(listOf(Pos(1, 1)))
        val setter = FixedSetter(config, bombs)
        
        // Initially no cells revealed.
        val r1 = setter.claimInsufficientInfo() as InsufficientInformationResponse.Agreed
        assertEquals(Pos(0, 0), r1.pos)
        
        val r2 = setter.claimInsufficientInfo() as InsufficientInformationResponse.Agreed
        assertEquals(Pos(1, 0), r2.pos)
        
        val r3 = setter.claimInsufficientInfo() as InsufficientInformationResponse.Agreed
        assertEquals(Pos(0, 1), r3.pos)

        val r4 = setter.claimInsufficientInfo() as InsufficientInformationResponse.Agreed
        assertEquals(Pos(1, 1), r4.pos)
        assertEquals(CellState.Bomb, r4.state)
    }

    @Test
    fun testReveal() {
        val config = GameConfig(3, 3, 1)
        val bombs = BombList(listOf(Pos(1, 1)))
        val setter = FixedSetter(config, bombs)
        
        val state = setter.reveal(Pos(1, 1))
        assertEquals(CellState.Bomb, state)
        
        val stateSafe = setter.reveal(Pos(0, 0))
        assertEquals(CellState.Safe(1), stateSafe)
    }
}
