<%@ page contentType="text/html;charset=UTF-8" language="java" %>
<%@ taglib prefix="c" uri="jakarta.tags.core" %>
<%@ taglib prefix="fn" uri="jakarta.tags.functions" %>
<%@ taglib prefix="fmt" uri="jakarta.tags.fmt" %>
<!DOCTYPE html>
<html lang="en">
<head>
    <meta charset="UTF-8">
    <meta name="viewport" content="width=device-width, initial-scale=1">
    <title>ReUseLoop - <c:if test="${mine}">My </c:if>Resources</title>
    <jsp:include page="/WEB-INF/views/common/styles.jsp"/>
</head>
<body>
<jsp:include page="/WEB-INF/views/common/header.jsp"/>

<c:set var="authUser" value="${sessionScope.authUser}"/>
<c:set var="listAction" value="${mine ? '/resources/mine' : '/resources'}"/>

<main>
    <h1><c:if test="${mine}">My </c:if>Resources</h1>

    <c:if test="${param.deleted == '1'}">
        <p class="toast success">Resource removed successfully.</p>
    </c:if>
    <c:if test="${param.deleteRejected == '1'}">
        <p class="toast error">This resource cannot be deleted because it has active reservations, pending waitlist claims or completed exchange history.</p>
    </c:if>
    <c:if test="${not empty error}">
        <p class="toast error"><c:out value="${error}"/></p>
    </c:if>

    <div class="toolbar">
        <c:if test="${not mine}">
            <form method="get" action="${pageContext.request.contextPath}/resources">
                <input type="hidden" name="page" value="1"/>
                <label>Search <input type="text" name="q" value="<c:out value='${q}'/>" placeholder="Title or description"></label>
                <label>Category
                    <select name="category">
                        <option value="">All</option>
                        <c:forEach items="${categories}" var="cat">
                            <option value="${cat.id}" <c:if test="${cat.id == category}">selected</c:if>><c:out value="${cat.name}"/></option>
                        </c:forEach>
                    </select>
                </label>
                <label>Condition
                    <select name="condition">
                        <option value="">All</option>
                        <c:forEach items="${conditions}" var="cond">
                            <option value="${cond}" <c:if test="${cond == condition}">selected</c:if>><c:out value="${cond}"/></option>
                        </c:forEach>
                    </select>
                </label>
                <label>Availability
                    <select name="status">
                        <option value="">All</option>
                        <c:forEach items="${statuses}" var="state">
                            <option value="${state}" <c:if test="${state == status}">selected</c:if>><c:out value="${state}"/></option>
                        </c:forEach>
                    </select>
                </label>
                <button type="submit">Filter</button>
                <a href="${pageContext.request.contextPath}/resources" class="btn secondary">Clear</a>
            </form>
        </c:if>
        <a href="${pageContext.request.contextPath}/resources/publish" class="btn">+ Publish a resource</a>
    </div>

    <c:set var="totalPages" value="${(total + limit - 1) div limit}"/>
    <c:if test="${total == 0}">
        <div class="empty">
            <c:choose>
                <c:when test="${mine}">
                    <p>You have not published any resources yet.</p>
                    <p><a href="${pageContext.request.contextPath}/resources/publish">Publish your first resource</a></p>
                </c:when>
                <c:otherwise>
                    <p>No resources match your search.</p>
                    <c:if test="${not empty q or not empty category or not empty condition or not empty status}">
                        <p><a href="${pageContext.request.contextPath}/resources">Clear filters and browse all resources</a></p>
                    </c:if>
                </c:otherwise>
            </c:choose>
        </div>
    </c:if>
    <c:if test="${total > 0}">
        <p class="meta">Showing <c:out value="${offset + 1}"/> to <c:out value="${offset + fn:length(resources)}"/> of <c:out value="${total}"/> resources.</p>
        <div class="grid">
            <c:forEach items="${resources}" var="resource">
                <c:set var="canManage" value="${authUser.admin or authUser.id == resource.ownerId or (authUser.staffOrAdmin and authUser.department == resource.ownerDepartment)}"/>
                <div class="card">
                    <c:if test="${not empty resource.imageUrl}">
                        <img src="${pageContext.request.contextPath}/images/<c:out value='${resource.imageUrl}'/>" alt="<c:out value="${resource.title}"/>">
                    </c:if>
                    <h2><a href="${pageContext.request.contextPath}/resources/detail?id=${resource.id}"><c:out value="${resource.title}"/></a></h2>
                    <div class="meta">
                        <span><strong>Category:</strong> <c:out value="${resource.categoryName}"/></span>
                        <span><strong>Condition:</strong> <c:out value="${resource.itemCondition}"/></span>
                        <span class="badge <c:out value="${resource.status}"/>"><c:out value="${resource.status}"/></span>
                        <span><strong>Quantity:</strong> <c:out value="${resource.quantity}"/></span>
                        <span><strong>Location:</strong> <c:out value="${resource.location}"/></span>
                        <span><strong>Owner:</strong> <c:out value="${resource.ownerDepartment}"/></span>
                    </div>
                    <c:if test="${canManage}">
                        <div class="actions">
                            <a href="${pageContext.request.contextPath}/resources/edit?id=${resource.id}">Edit</a>
                            <form class="delete-form" method="post" action="${pageContext.request.contextPath}/resources/delete">
                                <input type="hidden" name="csrfToken" value="<c:out value='${sessionScope.csrfToken}'/>"/>
                                <input type="hidden" name="id" value="${resource.id}"/>
                                <button type="submit" onclick="return confirm('Delete this resource?')">Delete</button>
                            </form>
                        </div>
                    </c:if>
                </div>
            </c:forEach>
        </div>
        <div class="pagination">
            <c:if test="${page > 1}">
                <a href="${pageContext.request.contextPath}${listAction}?${filterQuery}&amp;page=${page - 1}">Previous</a>
            </c:if>
            <c:if test="${page <= 1}">
                <span class="disabled">Previous</span>
            </c:if>
            <span>Page <b>${page}</b> of <b><fmt:formatNumber value="${totalPages}" maxFractionDigits="0"/></b></span>
            <c:if test="${hasNext}">
                <a href="${pageContext.request.contextPath}${listAction}?${filterQuery}&amp;page=${page + 1}">Next</a>
            </c:if>
            <c:if test="${not hasNext}">
                <span class="disabled">Next</span>
            </c:if>
        </div>
    </c:if>
</main>

<jsp:include page="/WEB-INF/views/common/footer.jsp"/>
</body>
</html>
