package com.example

import android.content.pm.PackageManager
import android.os.Looper
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.cghesap.CgHesapApp
import com.example.cghesap.data.CgDatabase
import com.example.cghesap.data.CgRepository
import com.example.cghesap.data.LongJobEntity
import com.example.cghesap.ui.CalculatorViewModel
import com.example.cghesap.ui.keypad.KeyId
import com.example.cghesap.ui.keypad.KeyMap
import com.example.cghesap.ui.lcd.PixelFontRenderer
import com.example.cghesap.ui.screens.CalcAppId
import com.example.cghesap.work.ResumableComputeEngine
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class KeyMapAndRobolectricCujTest {

    @Test
    fun keyMapMdMatchesKeyMapKt100Percent() {
        val candidates = listOf(File("KEYMAP.md"), File("../KEYMAP.md"))
        val file = candidates.firstOrNull { it.exists() }
        assertNotNull("KEYMAP.md not found at workspace root", file)

        val rows = file!!.readLines()
            .filter { it.startsWith("| ") && !it.startsWith("| KeyId") && !it.startsWith("|---") }
            .map { line ->
                line.trim().removePrefix("|").removeSuffix("|").split("|").map { it.trim() }
            }

        assertEquals("KEYMAP.md must list all 50 physical/soft KeyId entries", KeyMap.allPhysicalKeys.size, rows.size)
        KeyMap.allPhysicalKeys.forEachIndexed { idx, key ->
            val r = rows[idx]
            assertEquals("Row $idx KeyId mismatch", key.name, r[0])
            assertEquals("Key ${key.name} primary mismatch", key.primary, r[1])
            assertEquals("Key ${key.name} shiftLabel mismatch", key.shiftLabel, r[2])
            assertEquals("Key ${key.name} alphaLabel mismatch", key.alphaLabel, r[3])
            assertEquals("Key ${key.name} style mismatch", key.style.name, r[4])
        }
    }

    @Test
    fun offlineManifestHasNoInternetPermissionAndZeroCasioBranding() {
        val app = ApplicationProvider.getApplicationContext<CgHesapApp>()
        val pkgInfo = app.packageManager.getPackageInfo(app.packageName, PackageManager.GET_PERMISSIONS)
        val perms = pkgInfo.requestedPermissions?.toList().orEmpty()
        assertFalse("INTERNET permission MUST NOT be present!", perms.contains(android.Manifest.permission.INTERNET))
        assertFalse("ACCESS_NETWORK_STATE permission MUST NOT be present!", perms.contains(android.Manifest.permission.ACCESS_NETWORK_STATE))
        assertFalse("CAMERA permission MUST NOT be present on authentic OS 3.80!", perms.contains(android.Manifest.permission.CAMERA))

        // Verify zero Casio / fx-CG50 branding in resources
        val appName = app.getString(R.string.app_name)
        assertEquals("CG Hesap", appName)
        assertFalse(appName.contains("Casio", ignoreCase = true))
        assertFalse(appName.contains("CG50", ignoreCase = true))
    }

    @Test
    fun roomDatabaseCrudAndBackupRestoreRoundtrip() = runBlocking {
        val app = ApplicationProvider.getApplicationContext<CgHesapApp>()
        val db = Room.inMemoryDatabaseBuilder(app, CgDatabase::class.java).allowMainThreadQueries().build()
        val repo = CgRepository(db)

        repo.addHistory("RUN", "2+2", "4", "4")
        repo.saveProgram("TEST1", "BASIC", "1→A\nA◢")
        repo.saveActivity("Ders Notu", "=sin(30)")

        assertEquals(1, repo.history.first().size)
        assertEquals(1, repo.programs.first().size)
        assertEquals(1, repo.activities.first().size)

        val backupJson = repo.exportBackupJson()
        assertTrue(backupJson.contains("TEST1"))

        repo.clearAllMemory()
        assertEquals(0, repo.history.first().size)

        val restoredCount = repo.importBackupJson(backupJson)
        assertTrue(restoredCount >= 1)
        assertEquals(1, repo.history.first().size)
        db.close()
    }

    @Test
    fun longCompute5HourSimulatedCheckpointKillAndResumeMatchesUninterrupted() = runBlocking {
        val app = ApplicationProvider.getApplicationContext<CgHesapApp>()
        val db = Room.inMemoryDatabaseBuilder(app, CgDatabase::class.java).allowMainThreadQueries().build()
        val repo = CgRepository(db)

        val totalSteps = 10_000L
        val paramsJson = JSONObject().apply { put("totalSteps", totalSteps) }.toString()

        // 1. Reference uninterrupted run
        val refJob = LongJobEntity(id = 1, kind = "SIMULATED_5H", paramsJson = paramsJson, state = "RUNNING")
        val expectedResult = ResumableComputeEngine.executeWithCheckpoints(
            job = refJob,
            cpuThrottlePercent = 100,
            checkpointEverySteps = 500L
        ) { _, _, _, _ -> }

        // 2. Run with simulated process kill / cancellation at ~40% progress
        val jobId = repo.upsertLongJob(LongJobEntity(kind = "SIMULATED_5H", paramsJson = paramsJson, state = "RUNNING"))
        var killedAtStep = 0L
        val partialJob = launch {
            val entity = repo.getLongJob(jobId)!!
            ResumableComputeEngine.executeWithCheckpoints(
                job = entity,
                cpuThrottlePercent = 100,
                checkpointEverySteps = 500L
            ) { step, _, prog, blob ->
                repo.upsertLongJob(entity.copy(state = "RUNNING", progress = prog, checkpointBlob = blob))
                if (step >= 4000L) {
                    killedAtStep = step
                    cancel(CancellationException("Simulated process kill"))
                }
            }
        }
        partialJob.join()
        assertTrue("Expected checkpoint >= 4000, got $killedAtStep", killedAtStep >= 4000L)

        // 3. Reload saved checkpoint from Room and resume to 100%
        val reloaded = repo.getLongJob(jobId)!!
        assertTrue(reloaded.checkpointBlob.isNotEmpty())
        var resumedStartStep = -1L
        val resumedResult = ResumableComputeEngine.executeWithCheckpoints(
            job = reloaded,
            cpuThrottlePercent = 100,
            checkpointEverySteps = 500L
        ) { step, _, prog, blob ->
            if (resumedStartStep == -1L) resumedStartStep = step
            repo.upsertLongJob(reloaded.copy(state = "RUNNING", progress = prog, checkpointBlob = blob))
        }

        assertTrue("Resumed job must start after saved checkpoint ($killedAtStep), started at $resumedStartStep", resumedStartStep > killedAtStep)
        assertEquals("Resumed result MUST match uninterrupted reference!", expectedResult, resumedResult)
        db.close()
    }

    @Test
    fun viewModelAll23OfficialOs380AppsKeyPressEvaluationAndExamModeCuj() = runBlocking {
        val app = ApplicationProvider.getApplicationContext<CgHesapApp>()
        val vm = CalculatorViewModel(app)

        // 1. Verify EXACT 23 official OS 3.80 Main Menu apps (1–9, A–N) & verify 6 soft key slots exist
        assertEquals(23, CalcAppId.menuApps.size)
        val expectedShortcuts = listOf(
            "1", "2", "3", "4", "5", "6", "7", "8", "9",
            "A", "B", "C", "D", "E", "F", "G", "H", "I", "J", "K", "L", "M", "N"
        )
        assertEquals(expectedShortcuts, CalcAppId.menuApps.map { it.shortcut })
        assertEquals(CalcAppId.PYTHON, CalcAppId.byShortcut("H"))
        assertEquals(CalcAppId.DISTRIBUTION, CalcAppId.byShortcut("N"))
        assertTrue("OS 3.80 Main Menu must have no bottom soft-key labels", vm.softKeyLabels().all { it.isEmpty() })

        for (appId in CalcAppId.menuApps) {
            vm.openApp(appId)
            assertEquals(appId, vm.state.value.activeApp)
            assertEquals(6, vm.softKeyLabels().size)
        }

        // 2. Run-Matrix physical keypad sequence: 2 + 3 × 4 EXE -> 14
        vm.openApp(CalcAppId.RUN_MATRIX)
        listOf(KeyId.N2, KeyId.ADD, KeyId.N3, KeyId.MUL, KeyId.N4).forEach { vm.onKeyPress(it) }
        assertEquals("2+3×4", vm.state.value.inputText)
        vm.onKeyPress(KeyId.EXE)
        var attempts = 0
        while (vm.state.value.runLines.isEmpty() && attempts < 100) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(15)
            attempts++
        }
        assertEquals("14", vm.state.value.runLines.last().resultPrimary)

        // 3. SHIFT + x² -> √(12) -> 2√3 exact and S↔D toggle
        listOf(KeyId.SHIFT, KeyId.X_SQ, KeyId.N1, KeyId.N2, KeyId.RPAREN, KeyId.EXE).forEach { vm.onKeyPress(it) }
        attempts = 0
        while (vm.state.value.runLines.size < 2 && attempts < 100) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(15)
            attempts++
        }
        assertEquals("2√3", vm.state.value.runLines.last().resultExact)
        assertTrue(vm.state.value.runLines.last().showExact)
        vm.onKeyPress(KeyId.S_TO_D)
        assertFalse(vm.state.value.runLines.last().showExact)

        // 4. Exam Mode blocks restricted apps and requires exit code "1234"
        vm.toggleExamMode()
        assertTrue(vm.state.value.settings.examModeActive)
        vm.openApp(CalcAppId.E_ACTIVITY)
        assertNotEquals("eActivity must be blocked in Exam Mode", CalcAppId.E_ACTIVITY, vm.state.value.activeApp)
        vm.openApp(CalcAppId.PYTHON)
        assertNotEquals("Python must be blocked in Exam Mode", CalcAppId.PYTHON, vm.state.value.activeApp)

        vm.toggleExamMode("0000") // wrong code
        assertTrue(vm.state.value.settings.examModeActive)
        vm.toggleExamMode("1234") // correct code
        assertFalse(vm.state.value.settings.examModeActive)

        // 5. PixelFontRenderer PNG snapshot sanity
        val bmp = PixelFontRenderer.renderSnapshotBitmap("Run-Matrix", listOf("2+3×4", "  = 14"), vm.softKeyLabels())
        assertEquals(768, bmp.width)
        assertEquals(432, bmp.height)
        bmp.recycle()
    }

    @Test
    fun dpadNavigationWorksAcrossMainMenuOverlaysAndSubApps() {
        val app = ApplicationProvider.getApplicationContext<CgHesapApp>()
        val vm = CalculatorViewModel(app)

        // Start on Main Menu at index 0
        vm.onKeyPress(KeyId.MENU)
        assertEquals(CalcAppId.MAIN_MENU, vm.state.value.activeApp)
        assertEquals(0, vm.state.value.menuSelectionIndex)

        // RIGHT -> 1, DOWN -> 5, LEFT -> 4, UP -> 0, UP wrap -> (0 - 4 + 23) % 23 = 19 (GRAPH_3D)
        vm.onKeyPress(KeyId.RIGHT)
        assertEquals(1, vm.state.value.menuSelectionIndex)
        vm.onKeyPress(KeyId.DOWN)
        assertEquals(5, vm.state.value.menuSelectionIndex)
        vm.onKeyPress(KeyId.LEFT)
        assertEquals(4, vm.state.value.menuSelectionIndex)
        vm.onKeyPress(KeyId.UP)
        assertEquals(0, vm.state.value.menuSelectionIndex)
        vm.onKeyPress(KeyId.UP)
        assertEquals(19, vm.state.value.menuSelectionIndex)

        // EXE / center OK opens the selected menu app (#19 = GRAPH_3D)
        val expectedApp = CalcAppId.menuApps[19]
        vm.onKeyPress(KeyId.EXE)
        assertEquals(expectedApp, vm.state.value.activeApp)

        // OPTN overlay cycles categories on LEFT/RIGHT and closes on EXE
        vm.onKeyPress(KeyId.OPTN)
        assertEquals(com.example.cghesap.ui.OverlayPanel.OPTN, vm.state.value.overlay)
        val startCat = vm.state.value.optnCategoryIndex
        vm.onKeyPress(KeyId.RIGHT)
        assertEquals((startCat + 1) % 6, vm.state.value.optnCategoryIndex)
        vm.onKeyPress(KeyId.LEFT)
        assertEquals(startCat, vm.state.value.optnCategoryIndex)
        vm.onKeyPress(KeyId.EXE)
        assertEquals(com.example.cghesap.ui.OverlayPanel.NONE, vm.state.value.overlay)

        // Sub-apps switch tabs on LEFT/RIGHT
        vm.openApp(CalcAppId.STATISTICS)
        assertEquals(0, vm.state.value.statSubTab)
        vm.onKeyPress(KeyId.RIGHT)
        assertEquals(1, vm.state.value.statSubTab)
        vm.onKeyPress(KeyId.LEFT)
        assertEquals(0, vm.state.value.statSubTab)

        vm.openApp(CalcAppId.EQUATION)
        val eqBefore = vm.state.value.eqSubMode
        vm.onKeyPress(KeyId.RIGHT)
        assertEquals((eqBefore + 1) % 4, vm.state.value.eqSubMode)

        vm.openApp(CalcAppId.FINANCIAL)
        val finBefore = vm.state.value.finSubTab
        vm.onKeyPress(KeyId.RIGHT)
        assertEquals((finBefore + 1) % 4, vm.state.value.finSubTab)

        vm.openApp(CalcAppId.CONVERSION)
        val convBefore = vm.state.value.convSubTab
        vm.onKeyPress(KeyId.RIGHT)
        assertEquals((convBefore + 1) % 4, vm.state.value.convSubTab)
    }
}
