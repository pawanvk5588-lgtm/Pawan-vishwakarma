package com.example

import com.example.data.model.SkinCatalog
import com.example.data.model.WeaponCatalog
import com.example.game.BattleSimulation
import com.example.game.GamePhase
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BattleSimulationTest {

    @Test
    fun `terrain height returns valid island elevation`() {
        val centerY = BattleSimulation.getTerrainHeight(0f, 0f)
        val oceanY = BattleSimulation.getTerrainHeight(220f, 220f)
        assertTrue("Center island should be above ocean", centerY > oceanY)
    }

    @Test
    fun `simulation initializes Free Fire 200 HP, 30 combatants, and Bermuda POIs`() {
        val sim = BattleSimulation(
            localUserId = "test_user",
            localCallsign = "Tester",
            localSkin = SkinCatalog.all.first(),
            initialWeapon = WeaponCatalog.all.first()
        )
        assertEquals(200, BattleSimulation.MAX_HP)
        assertEquals(200, sim.hp)
        assertEquals(29, sim.bots.size)
        assertEquals(30, sim.totalParticipants)
        assertTrue(BattleSimulation.POIS.any { it.name == "Clock Tower" })
        assertTrue(SkinCatalog.all.all { it.skinToneRgb.size == 3 && it.hairRgb.size == 3 })
    }

    @Test
    fun `deployGlooWall and throwFragGrenade consume ammo and spawn entities in combat`() {
        val sim = BattleSimulation(
            localUserId = "test_user",
            localCallsign = "Tester",
            localSkin = SkinCatalog.all.first(),
            initialWeapon = WeaponCatalog.all.first()
        )
        // Eject and drop quickly to ground combat
        sim.jumpOrDeployChute()
        repeat(240) {
            if (sim.phase == GamePhase.COMBAT) return@repeat
            sim.step(0.05f)
        }
        assertEquals(GamePhase.COMBAT, sim.phase)

        val initialGloo = sim.glooWallsCount
        val initialFrags = sim.fragGrenadesCount
        sim.deployGlooWall()
        assertEquals(initialGloo - 1, sim.glooWallsCount)
        assertEquals(1, sim.glooWalls.size)

        sim.throwFragGrenade()
        assertEquals(initialFrags - 1, sim.fragGrenadesCount)
        assertEquals(1, sim.grenades.size)
    }
}
