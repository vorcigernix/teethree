package com.example.teethree.ui

/** The system gesture and toolbar use the same parent destination. */
internal enum class AppRoute {
    AdvancedSettings,
    Attachment,
    Browser,
    Cloud,
    Device,
    Environment,
    History,
    HistorySearch,
    Mcp,
    New,
    Notifications,
    Pair,
    Project,
    ProjectOnboarding,
    Settings,
    Share,
    Shares,
    Terminal,
    ThreadSettings,
    Tools,
    Usage,
    UsageDetails,
    Workspace;

    val parent: AppRoute
        get() = when (this) {
            AdvancedSettings -> Environment
            ProjectOnboarding -> Project
            Share -> Shares
            Shares, UsageDetails, Notifications, Usage, Environment, Cloud, Pair -> Settings
            else -> Workspace
        }
}
