package com.thatguycy.worlddynamicsengine.listener.diplomacy;

import com.thatguycy.worlddynamicsengine.manager.diplomacy.ContractManager;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerEditBookEvent;

/** 将签署的可写书籍转换为持久化契约提案。 */
public final class ContractBookListener implements Listener {
    private final ContractManager contractManager;

    public ContractBookListener(ContractManager contractManager) {
        this.contractManager = contractManager;
    }

    @EventHandler
    public void onBookSign(PlayerEditBookEvent event) {
        contractManager.onBookEdit(event);
    }
}
