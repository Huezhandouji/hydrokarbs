package com.hydrokarbs;

import java.util.List;

import org.bukkit.plugin.ServicePriority;
import org.bukkit.plugin.java.JavaPlugin;

import com.hydrokarbs.api.HydrokarbsApi;
import com.hydrokarbs.command.HydrokarbsCommand;
import com.hydrokarbs.command.SessionCommand;

/**
 * 主类:退化为几行委托(18 号修正案 D12;★v1.21 懒加载改造,2026-11-23)。
 * onEnable <b>不装配</b>——只登记公共面网关({@link LazyHydrokarbsApiWrapper} =
 * ServicesManager 登记对象)与 Brigadier 命令树;装配后延到首次 api 调用或
 * 命令触碰(懒加载,装配点唯一在网关)。命令树必须随 onEnable 注册:
 * Brigadier 生命周期事件只在启动/重载窗口发火,装配后移则命令永失注册位——
 * 命令树经 {@code Supplier} 延迟解析会话服务(触碰时装配)。
 * onDisable = 先摘网关(幂等)→ 已装配则 {@code HydrokarbsAssembly.shutdown(ctx)};
 * 未装配 → 无可关停(零装配即零善后)。装配失败不再发生于 onEnable(原「上抛 =
 * 服务端禁用」口径随之消亡)——懒装配失败上抛给首次触碰方,响亮不吞。
 */
public final class HydrokarbsPlugin extends JavaPlugin {

    private LazyHydrokarbsApiWrapper lazyApi;

    @Override
    public void onEnable() {
        // ★v1.21 懒加载:onEnable 零装配——公共面 = 懒装配网关(首次 api 调用/
        // 命令触碰才执行 HydrokarbsAssembly.assemble,装配点唯一在网关内)。
        lazyApi = new LazyHydrokarbsApiWrapper(() -> HydrokarbsAssembly.assemble(this), getLogger());
        getServer().getServicesManager()
                .register(HydrokarbsApi.class, lazyApi, this, ServicePriority.Normal);
        // 命令树随 onEnable 注册(生命周期事件只在启动/重载窗口发火);子命令经
        // Supplier 延迟解析会话服务——命令触碰 = 隐式装配,与 api 面同一闸。
        HydrokarbsCommand.register(this, List.of(new SessionCommand(lazyApi::requireSessions)));
        getLogger().info("Hydrokarbs enabled(懒加载待命:首次 API 调用或命令触碰时装配)");
    }

    @Override
    public void onDisable() {
        if (lazyApi != null) {
            lazyApi.markDisabled();
            // 公共面先摘(幂等):防 reload 窗口第三方 load() 拿到悬挂网关
            getServer().getServicesManager().unregister(HydrokarbsApi.class, lazyApi);
            HydrokarbsAssembly.Context context = lazyApi.assembledContext();
            if (context != null) {
                HydrokarbsAssembly.shutdown(context);
            }
            lazyApi = null;
        }
    }
}
