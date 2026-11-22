<%@ page contentType="text/html;charset=UTF-8" language="java" %>
<%@ taglib prefix="c" uri="jakarta.tags.core" %>
<!DOCTYPE html>
<html lang="en">
<head>
    <meta charset="UTF-8">
    <meta name="viewport" content="width=device-width, initial-scale=1">
    <title>ReUseLoop - Resource Details</title>
    <c:import page="/WEB-INF/views/common/styles.jsp"/>
</head>
<body>
<c:import page="/WEB-INF/views/common/header.jsp"/>

<c:set var="contextPath" value="${pageContext.request.contextPath}"/>
<c:set var="authUser" value="${sessionScope.authUser}"/>
<c:set var="resource" value="${resource}"/>
<c:set var="canManage" value="${authUser.admin or authUser.id == resource.ownerId or (authUser.staffOrAdmin and authUser.department == resource.ownerDepartment)}"/>

<main>
    <h1>Resource Details</h1>

    <c:if test="${not empty param.deleteRejected}">
        <p class="toast error">This resource cannot be deleted because it has active reservations or completed exchange history.</p>
    </c:if>

    <a href="${contextPath}/resources">&larr; Back to browse</a>

    <div class="toolbar" style="border-bottom:none; margin-top:1rem;">
        <c:if test="${canManage}">
            <a href="${contextPath}/resources/edit?id=${resource.id}" class="btn">Edit</a>
            <form class="delete-form" method="post" action="${contextPath}/resources/delete" style="display:inline;">
                <input type="hidden" name="csrfToken" value="${sessionScope.csrfToken}"/>
                <input type="hidden" name="id" value="${resource.id}"/>
                <button type="submit" class="btn-outline delete" onclick="return confirm('Delete this resource?')">Delete</button>
            </form>
        </c:if>
    </div>

    <div class="grid" style="max-width: 900px;">
        <div class="card" style="grid-column: 1 / -1;">
            <c:if test="${not empty resource.imageUrl}">
                <img src="${contextPath}/images/<c:out value='${resource.imageUrl}'/>" alt="<c:out value="${resource.title}"/>">
            </c:if>
            <h2><c:out value="${resource.title}"/></h2>
            <div class="meta">
                <span><strong>Category:</strong> <c:out value="${resource.categoryName}"/></span>
                <span><strong>Condition:</strong> <c:out value="${resource.itemCondition}"/></span>
                <span class="badge <c:out value="${resource.status}"/>"><c:out value="${resource.status}"/></span>
                <span><strong>Quantity:</strong> <c:out value="${resource.quantity}"/></span>
                <span><strong>Location:</strong> <c:out value="${resource.location}"/></span>
                <span><strong>Owner department:</strong> <c:out value="${resource.ownerDepartment}"/></span>
                <span><strong>Published:</strong> <c:out value="${resource.createdAt}"/></span>
            </div>
            <p><strong>Description:</strong></p>
            <p><c:out value="${resource.description}"/></p>
        </div>
    </div>
</main>

<c:import page="/WEB-INF/views/common/footer.jsp"/>
</body>
</html>
