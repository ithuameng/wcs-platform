package com.warehouse.wcs.ui;

import com.warehouse.wcs.model.Position;
import com.warehouse.wcs.model.PositionState;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.collections.transformation.SortedList;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.*;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;

import java.util.function.Consumer;
import java.util.function.Function;

/**
 * 库位表格视图（TableView + 分页控件）
 * <p>
 * 职责：
 *   - 构建 TableView（列定义、行工厂、排序绑定、Ctrl+C 复制）
 *   - 分页控件（上一页/下一页/页码信息）
 *   - 行选中回调、右键菜单工厂
 */
public class PositionTablePanel {

    private static final int PAGE_SIZE = 20;

    private final SortedList<Position> sortedItems;
    private final ObservableList<Position> pageItems = FXCollections.observableArrayList();
    private final TableView<Position> table;
    private final Label pageLabel;
    private final Button prevPageBtn;
    private final Button nextPageBtn;
    private int currentPage = 0;
    private int totalPages = 0;
    private final VBox node;
    private final Consumer<Position> onRowSelected;
    private final Function<Position, ContextMenu> contextMenuFactory;
    private final Consumer<String> onCopy;

    @SuppressWarnings("unchecked")
    public PositionTablePanel(SortedList<Position> sortedItems,
                              Consumer<Position> onRowSelected,
                              Function<Position, ContextMenu> contextMenuFactory,
                              Consumer<String> onCopy) {
        this.sortedItems = sortedItems;
        this.onRowSelected = onRowSelected;
        this.contextMenuFactory = contextMenuFactory;
        this.onCopy = onCopy;

        // ── TableView ──
        table = new TableView<>(pageItems);
        table.setPrefHeight(260);
        table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY);
        table.getStyleClass().add("pos-list");
        table.setRowFactory(tv -> new TableRow<Position>() {
            {
                selectedProperty().addListener((obs, wasSel, isSel) -> updateItem(getItem(), isEmpty()));
            }

            @Override
            protected void updateItem(Position item, boolean empty) {
                super.updateItem(item, empty);
                if (empty || item == null) {
                    setStyle("");
                    setContextMenu(null);
                    return;
                }
                setContextMenu(contextMenuFactory.apply(item));
                if (isSelected()) {
                    setStyle("-fx-background-color: #1e3a5f; -fx-text-background-color: #ffffff;");
                    return;
                }
                switch (item.getState()) {
                    case HAS_RACK_GOODS: setStyle("-fx-text-background-color: #4ade80;"); break;
                    case HAS_RACK:       setStyle("-fx-text-background-color: #60a5fa;"); break;
                    case LOCKED:         setStyle("-fx-background-color: #2a1a00; -fx-text-background-color: #fbbf24;"); break;
                    default:             setStyle("-fx-text-background-color: #94a3b8;"); break;
                }
            }
        });

        // 编码列
        TableColumn<Position, String> colCode = new TableColumn<>("编码");
        colCode.setCellValueFactory(data -> new javafx.beans.property.SimpleStringProperty(
                data.getValue().getPositionCode()));
        colCode.setPrefWidth(130);

        // 区域列
        TableColumn<Position, String> colZone = new TableColumn<>("区域");
        colZone.setCellValueFactory(data -> new javafx.beans.property.SimpleStringProperty(
                data.getValue().getZoneType() != null ? data.getValue().getZoneType().getDesc() : data.getValue().getZoneCode()));
        colZone.setPrefWidth(90);

        // 巷道列
        TableColumn<Position, String> colAisle = new TableColumn<>("巷道");
        colAisle.setCellValueFactory(data -> {
            String a = data.getValue().getAisleCode();
            return new javafx.beans.property.SimpleStringProperty(a != null ? a : "-");
        });
        colAisle.setPrefWidth(55);

        // 状态列
        TableColumn<Position, PositionState> colState = new TableColumn<>("状态");
        colState.setCellValueFactory(data ->
                new javafx.beans.property.SimpleObjectProperty<>(data.getValue().getState()));
        colState.setCellFactory(col -> new TableCell<Position, PositionState>() {
            @Override
            protected void updateItem(PositionState state, boolean empty) {
                super.updateItem(state, empty);
                if (empty || state == null) {
                    setText(null);
                    setStyle("");
                    return;
                }
                setText(state.getDesc());
                switch (state) {
                    case HAS_RACK_GOODS:
                        setStyle("-fx-text-fill: #4ade80; -fx-font-weight: bold;"); break;
                    case HAS_RACK:
                        setStyle("-fx-text-fill: #60a5fa; -fx-font-weight: bold;"); break;
                    case LOCKED:
                        setStyle("-fx-text-fill: #fbbf24; -fx-font-weight: bold;"); break;
                    default:
                        setStyle("-fx-text-fill: #94a3b8;"); break;
                }
            }
        });
        colState.setPrefWidth(80);

        // 托盘码列
        TableColumn<Position, String> colPallet = new TableColumn<>("托盘码");
        colPallet.setCellValueFactory(data -> {
            String pc = data.getValue().getPalletCode();
            return new javafx.beans.property.SimpleStringProperty(pc != null && !pc.isEmpty() ? pc : "-");
        });
        colPallet.setPrefWidth(100);

        // 锁定信息列
        TableColumn<Position, String> colLock = new TableColumn<>("锁定信息");
        colLock.setCellValueFactory(data -> {
            Position p = data.getValue();
            if (p.getState() == PositionState.LOCKED && p.getLockedByTask() != null) {
                long sec = (System.currentTimeMillis() - p.getLockedAt()) / 1000;
                return new javafx.beans.property.SimpleStringProperty(
                        p.getLockedByTask() + " (" + sec + "s)");
            }
            return new javafx.beans.property.SimpleStringProperty("");
        });
        colLock.setPrefWidth(130);

        colCode.setSortable(true); colZone.setSortable(true); colAisle.setSortable(true);
        colState.setSortable(true); colPallet.setSortable(true); colLock.setSortable(true);

        table.getColumns().addAll(colCode, colZone, colAisle, colState, colPallet, colLock);

        // 排序绑定
        sortedItems.comparatorProperty().bind(table.comparatorProperty());
        sortedItems.comparatorProperty().addListener((obs, o, n) -> goToPage(0));

        // 默认排序
        table.getSortOrder().add(colAisle);
        table.getSortOrder().add(colCode);
        colAisle.setSortType(TableColumn.SortType.ASCENDING);
        colCode.setSortType(TableColumn.SortType.ASCENDING);

        // 行选中回调
        table.getSelectionModel().selectedItemProperty().addListener((obs, oldVal, newVal) -> {
            if (newVal != null) onRowSelected.accept(newVal);
        });

        // Ctrl+C 复制
        table.setOnKeyPressed(event -> {
            if (event.isControlDown() && event.getCode() == javafx.scene.input.KeyCode.C) {
                Position selected = table.getSelectionModel().getSelectedItem();
                if (selected != null) {
                    onCopy.accept(selected.getPositionCode());
                }
                event.consume();
            }
        });

        // ── 表格包装 ──
        StackPane tableWrapper = new StackPane();
        tableWrapper.setMinHeight(200);
        VBox.setVgrow(tableWrapper, Priority.ALWAYS);
        tableWrapper.getChildren().add(table);

        // ── 分页栏 ──
        HBox pager = new HBox(8);
        pager.setAlignment(Pos.CENTER);
        pager.setPadding(new Insets(2, 0, 2, 0));

        prevPageBtn = new Button("◀ 上一页");
        prevPageBtn.getStyleClass().add("btn-secondary");
        prevPageBtn.setPrefWidth(80);
        prevPageBtn.setOnAction(e -> goToPage(currentPage - 1));

        pageLabel = new Label("");
        pageLabel.getStyleClass().add("form-label");

        nextPageBtn = new Button("下一页 ▶");
        nextPageBtn.getStyleClass().add("btn-secondary");
        nextPageBtn.setPrefWidth(80);
        nextPageBtn.setOnAction(e -> goToPage(currentPage + 1));

        Label pageSizeInfo = new Label("每页" + PAGE_SIZE + "条");
        pageSizeInfo.setStyle("-fx-text-fill: #64748b; -fx-font-size: 10px;");

        pager.getChildren().addAll(prevPageBtn, pageLabel, nextPageBtn, pageSizeInfo);

        // ── 组装 ──
        node = new VBox(4);
        node.getChildren().addAll(tableWrapper, pager);
        VBox.setVgrow(tableWrapper, Priority.ALWAYS);
    }

    public VBox getNode() {
        return node;
    }

    public TableView<Position> getTable() {
        return table;
    }

    public void goToPage(int page) {
        totalPages = Math.max(1, (int) Math.ceil((double) sortedItems.size() / PAGE_SIZE));
        currentPage = Math.max(0, Math.min(page, totalPages - 1));

        int from = currentPage * PAGE_SIZE;
        int to = Math.min(from + PAGE_SIZE, sortedItems.size());

        pageItems.clear();
        if (from < sortedItems.size()) {
            pageItems.addAll(sortedItems.subList(from, to));
        }

        if (pageLabel != null)
            pageLabel.setText(String.format("第 %d/%d 页 (共 %d 条)", currentPage + 1, totalPages, sortedItems.size()));
        if (prevPageBtn != null)
            prevPageBtn.setDisable(currentPage <= 0);
        if (nextPageBtn != null)
            nextPageBtn.setDisable(currentPage >= totalPages - 1);
    }

    /** 重置到第一页 */
    public void resetPage() {
        goToPage(0);
    }

    /** 获取当前页面大小 */
    public static int getPageSize() {
        return PAGE_SIZE;
    }
}
