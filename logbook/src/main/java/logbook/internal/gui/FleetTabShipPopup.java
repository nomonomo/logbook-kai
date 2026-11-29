package logbook.internal.gui;

import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import javafx.fxml.FXML;
import javafx.fxml.FXMLLoader;
import javafx.scene.control.Label;
import javafx.scene.image.ImageView;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;
import logbook.bean.AppConfig;
import logbook.bean.Chara;
import logbook.bean.Ship;
import logbook.bean.ShipMst;
import logbook.bean.SlotItem;
import logbook.bean.SlotItemCollection;
import logbook.bean.SlotitemEquiptype;
import logbook.bean.SlotitemMst;
import logbook.bean.SlotitemMstCollection;
import logbook.internal.Items;
import logbook.internal.LoggerHolder;
import logbook.internal.Ships;

/**
 * 艦隊タブポップアップ
 *
 */
public class FleetTabShipPopup extends VBox {

    @FXML
    private Label fuel;
    @FXML
    private Label fuelDesc;
    @FXML
    private Label bull;
    @FXML
    private Label bullDesc;
    @FXML
    private HBox planeBox;
    @FXML
    private Label plane;
    @FXML
    private Label planeDesc;

    private final Chara chara;

    private final Map<Integer, SlotItem> itemMap;
    
    /**
     * 艦隊タブポップアップのコンストラクタ
     *
     * @param chara キャラクター
     */
    public FleetTabShipPopup(Chara chara) {
        this(chara, SlotItemCollection.get().getSlotitemMap());
    }

    /**
     * 艦隊タブポップアップのコンストラクタ
     *
     * @param chara キャラクター
     * @param itemMap 装備マップ
     */
    public FleetTabShipPopup(Chara chara, Map<Integer, SlotItem> itemMap) {
        this.chara = chara;
        this.itemMap = itemMap;
        try {
            FXMLLoader loader = InternalFXMLLoader.load("logbook/gui/fleet_tab_popup.fxml");
            loader.setRoot(this);
            loader.setController(this);
            loader.load();
        } catch (IOException e) {
            LoggerHolder.get().error("FXMLのロードに失敗しました", e);
        }
    }

    @FXML
    void initialize() {
        if (this.chara.isShip()) {
            Ship ship = this.chara.asShip();
            Ships.shipMst(this.chara).map(ShipMst::getFuelMax).ifPresent(max -> {
                this.fuel.setText(ship.getFuel()*100/max+"%");
                this.fuelDesc.setText("("+ship.getFuel()+"/"+max+")");
            });
            Ships.shipMst(this.chara).map(ShipMst::getBullMax).ifPresent(max -> {
                this.bull.setText(ship.getBull()*100/max+"%");
                this.bullDesc.setText("("+ship.getBull()+"/"+max+")");
            });
            int maxPlane = Ships.onslotMax(ship)
                    .stream().filter(e -> e > 0).mapToInt(Integer::intValue).sum();
            if (maxPlane == 0) {
                this.planeBox.setVisible(false);
                this.planeBox.setManaged(false);
            } else {
                int total = ship.getOnslot().stream().filter(e -> e > 0).mapToInt(Integer::intValue).sum();
                if (total >= maxPlane) {
                    this.plane.setText("なし");
                } else {
                    this.plane.setText((maxPlane-total) + "機");
                    this.planeDesc.setText("(要ボーキ"+(maxPlane-total)*5 + ")");
                }
            }
            for (int i = 0; i < ship.getSlotnum(); i++) {
                this.getChildren().add(new FleetTabShipPopupItem(this.chara, this.itemMap, i));
            }
            if (ship.getSlotEx() != 0) {
                SlotItem item = this.itemMap.get(ship.getSlotEx());
                if (item != null) {
                    this.getChildren().add(new FleetTabShipPopupItem(this.chara, this.itemMap));
                }
            }
            double barrageRate = Ships.rocketBarrageActivationRate(ship);
            if (barrageRate != 0D) {
                Label rateLabel = new Label();
                rateLabel.setText("発動率");
                rateLabel.getStyleClass().add("title");
                this.getChildren().add(rateLabel);
                this.getChildren().add(new FleetTabShipPopupRate(barrageRate, "対空噴進弾幕"));
            }
            if (AppConfig.get().isShowEquipTypeOnShipPopup()) {
                Ships.shipMst(this.chara).ifPresent(this::addEquipableTypes);
            }
        } else {
            for (int i = 0; i < this.chara.getSlot().size(); i++) {
                if (this.chara.getSlot().get(i) > 0) {
                    this.getChildren().add(new FleetTabShipPopupItem(this.chara, this.itemMap, i));
                }
            }
            if (this.chara.isFriend()) {
                Integer slotEx = this.chara.asFriend().getSlotEx();
                if (slotEx != null && slotEx > 0) {
                    this.getChildren().add(new FleetTabShipPopupItem(this.chara, this.itemMap));
                }
            }
        }
    }

    /**
     * 自艦の題名。「艦名(Lv185 次Lvまで:残り 改装Lv55)」。
     * 最大レベルは次Lvまでを出さない。次改装が無いときは改装Lvを出さない。
     * 括弧の中が空のときは艦名だけ。
     *
     * @param ship 艦娘
     * @return 題名
     */
    public static String header(Ship ship) {
        String name = Ships.shipMst(ship).map(ShipMst::getName).orElse("");
        StringBuilder inside = new StringBuilder();
        if (ship.getLv() != null) {
            inside.append("Lv").append(ship.getLv());
        }
        Long remain = nextLevelExp(ship);
        if (remain != null) {
            if (inside.length() > 0) {
                inside.append(' ');
            }
            inside.append("次Lvまで:").append(remain);
        }
        String remodel = remodelText(ship);
        if (remodel != null) {
            if (inside.length() > 0) {
                inside.append(' ');
            }
            inside.append(remodel);
        }
        if (inside.length() == 0) {
            return name;
        }
        return name + "(" + inside + ")";
    }

    /**
     * 次のレベルまでの残り経験値。最大レベルや経験値が足りないときは null。
     *
     * @param ship 艦娘
     * @return 残り経験値
     */
    private static Long nextLevelExp(Ship ship) {
        List<Integer> exp = ship.getExp();
        if (exp == null || exp.size() < 2 || exp.get(1) == null || exp.get(1) <= 0) {
            return null;
        }
        return exp.get(1).longValue();
    }

    /**
     * 次の改装があるときの「改装Lv」。最終形態は null。
     *
     * @param ship 艦娘
     * @return 表示文
     */
    private static String remodelText(Ship ship) {
        return Ships.shipMst(ship)
                .filter(mst -> {
                    Integer afterShipId = mst.getAftershipid();
                    Integer afterLv = mst.getAfterlv();
                    return afterShipId != null && afterShipId > 0
                            && afterLv != null && afterLv > 0;
                })
                .map(mst -> "改装Lv" + mst.getAfterlv())
                .orElse(null);
    }

    /**
     * 装備できる種類を大分類ごとに足す。空の分類は出さない。
     *
     * @param mst 艦娘マスタ
     */
    private void addEquipableTypes(ShipMst mst) {
        boolean added = false;
        for (Map.Entry<String, List<SlotitemEquiptype>> category : Items.getCategories().entrySet()) {
            String names = category.getValue().stream()
                    .filter(type -> type != null && type.getId() != null && Ships.canEquip(mst, type.getId()))
                    .map(SlotitemEquiptype::getName)
                    .collect(Collectors.joining("、"));
            if (names.isEmpty()) {
                continue;
            }
            if (!added) {
                Label title = new Label("装備可能種類");
                title.getStyleClass().add("title");
                this.getChildren().add(title);
                added = true;
            }
            Label categoryName = new Label(category.getKey());
            categoryName.getStyleClass().add("item-title");
            Label typeNames = new Label(names);
            typeNames.setWrapText(true);
            typeNames.setPrefWidth(280);
            this.getChildren().add(new HBox(categoryName, typeNames));
        }
    }

    /**
     * 艦隊タブポップアップの装備
     *
     */
    private static class FleetTabShipPopupItem extends HBox {

        private static final int SLOT_EX = 6;

        @FXML
        private Label onslot;

        @FXML
        private Label maxeq;

        @FXML
        private ImageView image;

        @FXML
        private Label name;

        /** キャラクター */
        private Chara chara;

        /** スロット番号 */
        private int slotIndex;

        /** 装備マップ */
        private final Map<Integer, SlotItem> itemMap;

        /**
         * 艦隊タブポップアップのコンストラクタ(補強増設)
         *
         * @param chara キャラクター
         */
        public FleetTabShipPopupItem(Chara chara, Map<Integer, SlotItem> itemMap) {
            this(chara, itemMap, SLOT_EX);
        }

        /**
         * 艦隊タブポップアップのコンストラクタ
         *
         * @param chara キャラクター
         * @param slotIndex スロット番号
         */
        public FleetTabShipPopupItem(Chara chara, Map<Integer, SlotItem> itemMap, int slotIndex) {
            this.chara = chara;
            this.slotIndex = slotIndex;
            this.itemMap = itemMap;
            try {
                FXMLLoader loader = InternalFXMLLoader.load("logbook/gui/fleet_tab_popup_item.fxml");
                loader.setRoot(this);
                loader.setController(this);
                loader.load();
            } catch (IOException e) {
                LoggerHolder.get().error("FXMLのロードに失敗しました", e);
            }
        }

        @FXML
        void initialize() {
            if (this.chara.isShip()) {
                Ship ship = this.chara.asShip();

                Integer itemId = this.slotIndex == SLOT_EX
                        ? ship.getSlotEx() : this.chara.getSlot().get(this.slotIndex);

                SlotItem item = this.itemMap.get(itemId);

                List<Integer> maxeq = Ships.onslotMax(ship);
                Integer slotEq = maxeq.size() > this.slotIndex ? maxeq.get(this.slotIndex) : 0;
                if (slotEq != null && slotEq > 0) {
                    Integer onslot = ship.getOnslot().get(this.slotIndex);

                    this.onslot.setText(String.valueOf(onslot));
                    // 搭載機数が最大ではない
                    if (!slotEq.equals(onslot)) {
                        this.onslot.getStyleClass().add("alert");
                        this.maxeq.setText("/" + slotEq);
                    }
                    // 搭載機数が空
                    if (onslot == 0) {
                        this.onslot.getStyleClass().add("empty");
                    }
                }
                if (item != null) {
                    this.image.setImage(Items.itemImage(item));
                    this.name.setText(Items.name(item));

                    // 特定の装備以外は搭載機数をグレー表示にする
                    boolean isOnslot = Items.slotitemMst(item)
                            .map(Items::isAircraft)
                            .orElse(false);
                    if (!isOnslot) {
                        this.onslot.getStyleClass().add("disabled");
                    }
                } else {
                    this.name.setText("-");
                }
            } else {
                Integer itemId = this.slotIndex == SLOT_EX && this.chara.isFriend()
                        ? this.chara.asFriend().getSlotEx()
                        : this.chara.getSlot().get(this.slotIndex);
                SlotitemMst item = SlotitemMstCollection.get()
                        .getSlotitemMap()
                        .get(itemId);
                this.image.setImage(Items.itemImage(item));
                this.name.setText(item.getName());
            }
        }
    }

    /**
     * 艦隊タブポップアップの発動率
     *
     */
    private static class FleetTabShipPopupRate extends HBox {

        @FXML
        private Label kind;

        @FXML
        private Label percent;

        /** 発動率 */
        private double rate;

        /** 種類 */
        private String name;

        /**
         * 艦隊タブポップアップのコンストラクタ
         *
         * @param rate 発動率
         * @param name 種類
         */
        public FleetTabShipPopupRate(double rate, String name) {
            this.rate = rate;
            this.name = name;
            try {
                FXMLLoader loader = InternalFXMLLoader.load("logbook/gui/fleet_tab_popup_rate.fxml");
                loader.setRoot(this);
                loader.setController(this);
                loader.load();
            } catch (IOException e) {
                LoggerHolder.get().error("FXMLのロードに失敗しました", e);
            }
        }

        @FXML
        void initialize() {
            this.kind.setText(this.name);
            this.percent.setText(String.valueOf(this.rate) + "%");
        }
    }
}
