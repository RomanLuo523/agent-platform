package cn.aip.core.chat.model.response;

import java.util.List;

/**
 * Explore 概览响应。
 */
public class ExploreOverview {

    private List<ExploreMetricCard> coreMetrics;
    private List<ExploreMetricCard> documentMetrics;
    private List<ExploreMetricCard> governanceMetrics;
    private List<ExploreProviderMetric> providerMetrics;
    private List<ExploreRecentActivity> recentActivities;

    public List<ExploreMetricCard> getCoreMetrics() { return coreMetrics; }
    public void setCoreMetrics(List<ExploreMetricCard> v) { this.coreMetrics = v; }
    public List<ExploreMetricCard> getDocumentMetrics() { return documentMetrics; }
    public void setDocumentMetrics(List<ExploreMetricCard> v) { this.documentMetrics = v; }
    public List<ExploreMetricCard> getGovernanceMetrics() { return governanceMetrics; }
    public void setGovernanceMetrics(List<ExploreMetricCard> v) { this.governanceMetrics = v; }
    public List<ExploreProviderMetric> getProviderMetrics() { return providerMetrics; }
    public void setProviderMetrics(List<ExploreProviderMetric> v) { this.providerMetrics = v; }
    public List<ExploreRecentActivity> getRecentActivities() { return recentActivities; }
    public void setRecentActivities(List<ExploreRecentActivity> v) { this.recentActivities = v; }

    public static class ExploreMetricCard {
        private String label;
        private String value;
        private String description;
        private String hint;
        private String tone;
        public String getLabel() { return label; }
        public void setLabel(String v) { this.label = v; }
        public String getValue() { return value; }
        public void setValue(String v) { this.value = v; }
        public String getDescription() { return description; }
        public void setDescription(String v) { this.description = v; }
        public String getHint() { return hint; }
        public void setHint(String v) { this.hint = v; }
        public String getTone() { return tone; }
        public void setTone(String v) { this.tone = v; }
    }

    public static class ExploreProviderMetric {
        private String provider;
        private String category;
        private int count;
        public String getProvider() { return provider; }
        public void setProvider(String v) { this.provider = v; }
        public String getCategory() { return category; }
        public void setCategory(String v) { this.category = v; }
        public int getCount() { return count; }
        public void setCount(int v) { this.count = v; }
    }

    public static class ExploreRecentActivity {
        private String username;
        private String action;
        private String url;
        private Long createTime;
        private Long duration;
        public String getUsername() { return username; }
        public void setUsername(String v) { this.username = v; }
        public String getAction() { return action; }
        public void setAction(String v) { this.action = v; }
        public String getUrl() { return url; }
        public void setUrl(String v) { this.url = v; }
        public Long getCreateTime() { return createTime; }
        public void setCreateTime(Long v) { this.createTime = v; }
        public Long getDuration() { return duration; }
        public void setDuration(Long v) { this.duration = v; }
    }
}