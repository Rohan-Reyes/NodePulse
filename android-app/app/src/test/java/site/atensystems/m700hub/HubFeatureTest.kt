package site.atensystems.m700hub

import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import site.atensystems.m700hub.data.*

class HubFeatureTest {
    // Same settings as HubApiClient.
    private val json = Json { ignoreUnknownKeys = true; isLenient = true; coerceInputValues = true }

    @Test
    fun statusParsesDetailFields() {
        val s = json.decodeFromString<HubSnapshot>(
            """{"generated_at":1797928377.6,
            "system":{"hostname":"node","cpu_model":"CPU X","arch":"x86_64","max_mhz":3100,"cpu_percent":6.9,"cores":4,
              "mem_total":1000,"mem_used":500,"mem_cached":200,"swap_total":100,"swap_used":10,
              "storage_tiers":[{"label":"SSD","path":"/","total":100,"used":40,"free":55}],
              "drives":[{"dev":"/dev/sda","kind":"HDD","passed":true,"temp_c":43,"power_on_hours":7404,"wear_remaining_pct":null,"reallocated":0,"pending":null,"tbw_gb":16054.9}],
              "docker_summary":[{"name":"db","healthy":true,"status":"Up"}],
              "net_rx_total":141745399144,"net_tx_total":25186631008},
            "hardware":{"cores":[{"load":1.0}],"pmic":{"watts":3.9,"est_wall_w":13.7},
              "energy":{"kwh":2.31,"since":1794719047759.79,"peak_ts":1797761509045.85,"monthly_cost":0.28,"currency":"${'$'}"}},
            "services":[{"name":"A","unit":"a","pid":null,"memory":null,"cpu_percent":null,"uptime_s":null,"restarts":0,"availability":null,"standby":true,"active":"inactive"}],
            "extras":{"pihole":{"queries":10,"blocked":3,"percent":30.0,"domains":790832,"clients":14,"blocking":"enabled","timer":null},
              "visitors":{"8092":{"unique_visitors":1,"total_views":2,"today_visitors":0,"today_views":0}},
              "app_users":{"total_users":6735,"active_24h":1956},
              "app_downloads":{"github_total":12952,"github_latest":3275,"latest_tag":"v4.6"}}}""",
        )
        assertEquals("CPU X", s.system.cpuModel)
        assertEquals(141745399144L, s.system.netRxTotal)
        assertEquals(7404.0, s.system.drives[0].powerOnHours!!, 0.0)
        assertNull(s.system.drives[0].wearRemainingPct)
        assertEquals(13.7, s.hardware!!.pmic!!.estWallW!!, 0.0)
        assertEquals("$", s.hardware!!.energy!!.currency)
        assertNull(s.services[0].memory)
        assertEquals(false, s.services[0].isFault)
        assertEquals(14, s.extras!!.pihole!!.clients)
        assertEquals(1L, s.extras!!.visitors!!["8092"]!!.uniqueVisitors)
        assertEquals("v4.6", s.extras!!.appDownloads!!.latestTag)
    }

    @Test
    fun statusParsesWithMissingSectionsAndNulls() {
        val s = json.decodeFromString<HubSnapshot>(
            """{"system":{"cpu_percent":null,"net_rx_bps":null,"temp_c":null,"drives":null,"storage_tiers":null},"extras":{}}""",
        )
        assertNull(s.system.cpuPercent)
        assertNull(s.system.netRxBps)
        assertNull(s.system.netRxTotal)
        assertNull(s.system.cores)
        assertNull(s.hardware)
        assertNull(s.extras!!.pihole)
        assertTrue(s.system.drives.isEmpty())
        assertTrue(s.system.storageTiers.isEmpty())
        assertNull(json.decodeFromString<HubSnapshot>("{}").extras)
    }

    @Test
    fun activityParsesDisksUnitsContainersAndProcesses() {
        val a = json.decodeFromString<ActivityResponse>(
            """{"disk":{"disks":[{"dev":"sda","label":"HDD","mounts":["/data"],"read_bps":0,"write_bps":5,"busy_pct":0.0}],
              "history":[{"t":1000,"sda":[1,2]},{"t":6000,"sdb":[9,9]}],"sample_sec":5},
            "running":{"systemd":[{"unit":"a","desc":"d","pid":5,"memory":10,"uptime_s":3,"tracked":true}],
              "failed":["x.service","y"],
              "containers":[{"name":"c","state":"running","status":"Up (unhealthy)","image":"i","ports":[80]}]},
            "processes":{"list":[{"pid":1,"name":"init","cpu":null,"rss":100}],"total":295,"threads":1112,"running":0}}""",
        )
        assertEquals(listOf(Sample(1000, 3.0), Sample(6000, null)), a.disk!!.throughput("sda"))
        assertEquals(listOf("x.service", "y"), a.running!!.failed)
        assertEquals(listOf(80), a.running!!.containers[0].ports)
        assertEquals(false, a.running!!.containers[0].isOk)
        assertNull(a.processes!!.list[0].cpu)
        assertEquals(295, a.processes!!.total)

        val empty = json.decodeFromString<ActivityResponse>("{}")
        assertNull(empty.disk)
        assertNull(empty.running)
        assertNull(empty.processes)
    }

    @Test
    fun failedUnitNamesParseAlongsideTheRestOfTheResponse() {
        val a = json.decodeFromString<ActivityResponse>(
            """{"running":{"systemd":[{"unit":"ok"}],"failed":["foo","bar"],"containers":[{"name":"c","ports":[9980,5434]}]}}""",
        )
        assertEquals(listOf("foo", "bar"), a.running!!.failed)
        assertEquals("ok", a.running!!.systemd[0].unit)
        assertEquals(listOf(9980, 5434), a.running!!.containers[0].ports)
    }

    @Test
    fun historyParsesNullReadings() {
        val h = json.decodeFromString<HistoryResponse>(
            """{"points":[{"t":1797928260000,"cpu":5.8,"temp":52.0,"watts":null,"mem":43.8},{"t":1797928320000}]}""",
        )
        assertEquals(1797928260000L, h.points[0].t)
        assertNull(h.points[0].watts)
        assertNull(h.points[1].cpu)
        assertTrue(json.decodeFromString<HistoryResponse>("{}").points.isEmpty())
    }

    @Test
    fun hyper120AndSpeedtestHistoryParse() {
        val h = json.decodeFromString<Hyper120Response>(
            """{"range":"24h","bucket_sec":3600,"days":[{"t":1,"date":"d","gh_new":null,"new_users":18}],
            "summary":{"total_users":6735,"active_24h":1956,"new_users_today":null,"versions":[{"v":"5.0","total":800,"active_24h":735}]}}""",
        )
        assertEquals(18L, h.days[0].newUsers)
        assertNull(h.summary!!.newUsersToday)
        assertEquals("5.0", h.summary!!.versions[0].v)
        assertNull(json.decodeFromString<Hyper120Response>("{}").summary)

        val s = json.decodeFromString<SpeedtestHistoryResponse>(
            """{"history":[{"id":"a","timestamp":"2026-12-21T03:16:25.016Z","device":"Phone","clientIp":"10.0.0.2","downloadMbps":574.75,"uploadMbps":null,"pingMs":6.99,"streams":4}]}""",
        )
        assertEquals(574.75, s.history[0].downloadMbps!!, 0.0)
        assertNull(s.history[0].uploadMbps)
    }

    private fun samples(vararg v: Double?) = v.mapIndexed { i, x -> Sample(i * 60_000L, x) }

    @Test
    fun statsIgnoreNullsAndKeepMissingCurrent() {
        assertEquals(SeriesStats(null, 2.0, 4.0, 6.0), seriesStats(samples(2.0, null, 6.0, null)))
        assertEquals(SeriesStats(null, null, null, null), seriesStats(emptyList()))
    }

    @Test
    fun windowIsRelativeToNewestSample() {
        val all = samples(1.0, 2.0, 3.0, 4.0)
        assertEquals(listOf(3.0, 4.0), lastWindow(all, 120_000).map { it.v })
        assertTrue(lastWindow(emptyList(), 1000).isEmpty())
    }

    @Test
    fun segmentsSplitAtNullsAndPauses() {
        val data = samples(1.0, 2.0, null, 4.0) + Sample(3_600_000, 5.0)
        assertEquals(listOf(listOf(1.0, 2.0), listOf(4.0), listOf(5.0)), segments(data, gapThresholdMs(data)).map { s -> s.map { it.v } })
    }

    @Test
    fun downsampleAveragesBuckets() {
        val out = downsample(samples(1.0, 3.0, 5.0, 7.0), 120_000)
        assertEquals(listOf(2.0, 6.0), out.map { it.v })
        assertEquals(30_000L, out[0].t)
    }

    @Test
    fun nearestSampleReturnsNothingInsideGap() {
        val data = listOf(Sample(0, 1.0), Sample(600_000, 2.0))
        assertEquals(2.0, nearestSample(data, 590_000, 150_000)!!.v!!, 0.0)
        assertNull(nearestSample(data, 300_000, 150_000))
    }

    private val services = listOf(
        ServiceItem(group = "Infra", unit = "a", name = "Alpha", active = "active", link = ServiceLink(port = 80, public = "https://a.example.com")),
        ServiceItem(group = "Infra", unit = "b", name = "Beta", active = "failed", link = ServiceLink(port = 81)),
        ServiceItem(group = "Network", unit = "c", name = "Gamma", active = "inactive", standby = true),
        ServiceItem(group = "Network", unit = "d", name = "Delta", active = "active", portOpen = false),
    )

    @Test
    fun serviceFiltersAndStatus() {
        assertEquals(listOf("Beta"), filterServices(services, ISSUES_FILTER, "").map { it.name })
        assertEquals(listOf("Gamma", "Delta"), filterServices(services, "Network", "").map { it.name })
        assertEquals(listOf("Alpha"), filterServices(services, "All", "alph").map { it.name })
        assertEquals(listOf("Online", "Failed", "Standby", "Port closed"), services.map { it.statusLabel })
    }

    @Test
    fun appFilters() {
        assertEquals(listOf("Alpha"), filterApps(services, AppFilter.ONLINE, "").map { it.name })
        assertEquals(listOf("Alpha"), filterApps(services, AppFilter.PUBLIC, "").map { it.name })
        assertEquals(listOf("Beta"), filterApps(services, AppFilter.ALL, "bet").map { it.name })
    }

    @Test
    fun processSortingPutsMissingValuesLastAndDedupesPids() {
        val list = listOf(
            ProcessItem(pid = 1, name = "a", cpu = 1.0, rss = 300),
            ProcessItem(pid = 2, name = "b", cpu = null, rss = 500),
            ProcessItem(pid = 3, name = "c", cpu = 9.0, rss = null),
            ProcessItem(pid = 3, name = "c", cpu = 9.0, rss = null),
        )
        assertEquals(listOf(3L, 1L, 2L), filterProcesses(list, "", ProcessSort.CPU).map { it.pid })
        assertEquals(listOf(2L, 1L, 3L), filterProcesses(list, "", ProcessSort.MEMORY).map { it.pid })
        assertEquals(listOf(2L), filterProcesses(list, "b", ProcessSort.CPU).map { it.pid })
    }

    @Test
    fun localUrlUsesLanBaseAndSkipsPublicOnlyLinks() {
        assertEquals("http://10.0.0.2:80/", services[0].link!!.localUrl("http://10.0.0.2"))
        assertNull(ServiceLink(url = "https://x.example.com", public = "https://x.example.com").localUrl("http://10.0.0.2"))
        assertNull(ServiceLink(port = 80).localUrl(""))
    }

    private val config = ConnectionConfig(lanUrl = "http://lan", tailscaleUrl = "http://ts", tunnelUrl = "https://tunnel")

    @Test
    fun autoRouteTriesLanThenTailscaleThenTunnel() {
        assertEquals(
            listOf(RouteKind.LAN to "http://lan", RouteKind.TAILSCALE to "http://ts", RouteKind.TUNNEL to "https://tunnel"),
            routeCandidates(config, RouteMode.AUTO),
        )
        assertEquals(
            listOf(RouteKind.TAILSCALE, RouteKind.TUNNEL),
            routeCandidates(config.copy(lanUrl = ""), RouteMode.AUTO).map { it.first },
        )
    }

    @Test
    fun fixedRouteModeUsesOnlyThatUrl() {
        assertEquals(listOf(RouteKind.TUNNEL to "https://tunnel"), routeCandidates(config, RouteMode.TUNNEL))
        assertEquals(listOf(RouteKind.TAILSCALE to "http://ts"), routeCandidates(config, RouteMode.TAILSCALE))
        assertTrue(routeCandidates(config.copy(lanUrl = ""), RouteMode.LAN).isEmpty())
        assertEquals(RouteMode.AUTO, RouteMode.fromKey(null))
        assertEquals(RouteMode.LAN, RouteMode.fromKey("lan"))
    }
}
