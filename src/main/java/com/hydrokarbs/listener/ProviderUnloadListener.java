package com.hydrokarbs.listener;

import java.util.Objects;

import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.server.PluginDisableEvent;
import org.bukkit.plugin.Plugin;

import com.hydrokarbs.api.HydrokarbsApiImpl;

/**
 * 插件卸载兜底监听({@code PluginDisableEvent};14.38):任何插件 disable 时按
 * 提供方摘除其经 api 面注册的全部注册物——消费方无需自建善后,但句柄(订阅/
 * 注册物)仍应在 onDisable 显式反注册(防御性)。
 *
 * <p>单一职责块(★v1.18/36 号,ADR-0024:原「显式注册模式」职责块随模式注册
 * 机制整体退场;★v1.19/37 号:原「会话组件贡献」职责块随贡献通道一整体退场
 * ——会话级组件唯一来源 = {@code recipe.extraComponents},无注册物可摘):
 * <ol>
 *   <li>注册式地图:逐张走与 unregisterMap 同一守卫——正用拒绝 = 保留并 WARN
 *       (摘除被拒是特性,20-D4),不因下线强拆存活对局。</li>
 * </ol>
 */
public final class ProviderUnloadListener implements Listener {

    private final HydrokarbsApiImpl api;

    public ProviderUnloadListener(HydrokarbsApiImpl api) {
        this.api = Objects.requireNonNull(api, "api");
    }

    /** 插件禁用:按提供方摘除其注册物(幂等,重复派发无害)。 */
    @EventHandler(priority = EventPriority.NORMAL)
    public void onPluginDisable(PluginDisableEvent event) {
        Plugin plugin = event.getPlugin();
        api.unregisterMapsOf(plugin);               // ① ★v1.2 注册式地图(20-D4)
    }
}
