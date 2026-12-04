function setIntParam(params, name, value) {
    if (value !== '') params.set(name, value);
}

function bindCollectionForm(formId) {
    var form = document.getElementById(formId);
    form.addEventListener('submit', function (evt) {
        evt.preventDefault();
        var f = evt.target;
        var params = new URLSearchParams();
        var usernames = f.username.value.split(',')
            .map(function (name) { return name.trim(); })
            .filter(Boolean);
        params.set('username', usernames.join(','));
        setIntParam(params, 'size', f.size.value);
        params.set('showName', f.showName.checked);
        params.set('showUrl', f.showUrl.checked);
        if (f.sort) params.set('sort', f.sort.value);
        if (f.weight) params.set('weight', f.weight.value);
        setIntParam(params, 'overflow', f.overflow.value);
        setIntParam(params, 'repeat', f.repeat.value);
        params.set('includePrevOwned', f.includePrevOwned.checked);
        if (f.showOwners) params.set('showOwners', f.showOwners.checked);
        window.location.href = '/collection?' + params.toString();
    });
}
