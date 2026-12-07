package com.cqu.webgrade.domain.entity;

/**
 * 资源实体（sys_resource）：被保护的对象抽象（页面/接口/数据）。
 */
public class Resource extends BaseEntity {

    private String resourceName;
    private String resourceCode;
    private String resourceType;
    private String resourcePath;
    private String description;
    private Integer status;

    public String getResourceName() { return resourceName; }
    public void setResourceName(String resourceName) { this.resourceName = resourceName; }
    public String getResourceCode() { return resourceCode; }
    public void setResourceCode(String resourceCode) { this.resourceCode = resourceCode; }
    public String getResourceType() { return resourceType; }
    public void setResourceType(String resourceType) { this.resourceType = resourceType; }
    public String getResourcePath() { return resourcePath; }
    public void setResourcePath(String resourcePath) { this.resourcePath = resourcePath; }
    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }
    public Integer getStatus() { return status; }
    public void setStatus(Integer status) { this.status = status; }
}
