package logbook.bean;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.InputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import logbook.internal.AppQuestConditionLoader;
import logbook.plugin.PluginContainer;

/**
 * 艦隊条件の速度判定を検証する。
 */
class AppQuestConditionFleetConditionSpeedTest {

    /**
     * {@link logbook.internal.Ships} の static 初期化が {@link PluginContainer} 経由で
     * リソースを読むため、テスト前に初期化する（{@link AppQuestDurationTest} と同様）。
     */
    @BeforeAll
    static void initPluginContainer() {
        PluginContainer.getInstance().init(Collections.emptyList());
    }

    @Test
    void load_speedField_deserializesFromJson() throws Exception {
        try (InputStream in = getClass().getResourceAsStream("/logbook/quest/speed_test.json")) {
            AppQuestCondition root = AppQuestConditionLoader.load(in);
            AppQuestCondition.FleetCondition fleet = root.getFilter().getFleet();
            assertNotNull(fleet);
            AppQuestCondition.FleetCondition speed = fleet.getConditions().get(1);
            assertEquals("高速", speed.getSpeed());
            assertEquals("GE", speed.getOperator());
        }
    }

    @Test
    void test_ge_acceptsFastPlus() {
        AppQuestCondition.FleetCondition condition = speedGe("高速");

        assertTrue(condition.test(ships(15, 15)));
        assertTrue(condition.test(ships(10, 20)));
    }

    @Test
    void test_ge_rejectsSlow() {
        AppQuestCondition.FleetCondition condition = speedGe("高速");

        assertFalse(condition.test(ships(10, 5)));
    }

    @Test
    void test_omittedOperator_defaultsToGe() {
        AppQuestCondition.FleetCondition condition = new AppQuestCondition.FleetCondition();
        condition.setSpeed("高速");

        assertTrue(condition.test(ships(15)));
        assertFalse(condition.test(ships(5)));
    }

    @Test
    void test_fullwidthPlus_sameAsFastPlus() {
        AppQuestCondition.FleetCondition condition = speedGe("高速＋");

        assertTrue(condition.test(ships(15)));
        assertFalse(condition.test(ships(10)));
    }

    @Test
    void test_nullSoku_rejects() {
        AppQuestCondition.FleetCondition condition = speedGe("高速");
        Ship ship = new Ship();
        ship.setSoku(null);

        assertFalse(condition.test(new ArrayList<>(List.of(ship))));
    }

    @Test
    void test_and_speedDoesNotConsumeFlagship() {
        AppQuestCondition.FleetCondition flagship = new AppQuestCondition.FleetCondition();
        flagship.setStype(new LinkedHashSet<>(List.of("軽空母")));
        flagship.setOrder(1);

        AppQuestCondition.FleetCondition speed = speedGe("高速");

        AppQuestCondition.FleetCondition fleet = new AppQuestCondition.FleetCondition();
        fleet.setOperator("AND");
        fleet.setConditions(List.of(speed, flagship));

        ShipMst mst = new ShipMst();
        mst.setId(11);
        mst.setName("軽空");
        mst.setStype(7);
        ShipMstCollection.get().getShipMap().put(11, mst);
        Stype stype = new Stype();
        stype.setId(7);
        stype.setName("軽空母");
        StypeCollection.get().getStypeMap().put(7, stype);

        Ship carrier = new Ship();
        carrier.setShipId(11);
        carrier.setSoku(10);

        assertTrue(fleet.test(new ArrayList<>(List.of(carrier))));
    }

    @Test
    void toString_ge_displaysSpeedAtLeast() {
        AppQuestCondition.FleetCondition condition = speedGe("高速");

        assertEquals("艦隊速度が高速以上", condition.toString());
    }

    private static AppQuestCondition.FleetCondition speedGe(String speed) {
        AppQuestCondition.FleetCondition condition = new AppQuestCondition.FleetCondition();
        condition.setSpeed(speed);
        condition.setOperator("GE");
        return condition;
    }

    private static List<Ship> ships(int... soku) {
        List<Ship> ships = new ArrayList<>();
        for (int value : soku) {
            Ship ship = new Ship();
            ship.setSoku(value);
            ships.add(ship);
        }
        return ships;
    }
}
