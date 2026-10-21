// Access to the API. URLs are relative, so the app also works behind a path prefix (nginx /components/).

async function request(method, url, body) {
    const options = {method, headers: {Accept: 'application/json'}};
    if (body !== undefined) {
        options.headers['Content-Type'] = 'application/json';
        options.body = JSON.stringify(body);
    }
    const response = await fetch(url, options);
    const text = await response.text();
    const data = text ? JSON.parse(text) : {};
    if (!response.ok) {
        throw new Error(data.message ?? `${response.status} ${response.statusText}`);
    }
    return data;
}

export const fetchCategories = () => request('GET', 'api/categories');
export const createCategory = (parentId, name, aliases = []) => request('POST', 'api/categories', {parentId, name, aliases});
export const updateCategory = (id, {name, parentId, aliases, order}) =>
    request('PUT', `api/categories/${encodeURIComponent(id)}`, {name, parentId, aliases, order});
export const deleteCategory = (id, reassignTo) => request('DELETE',
    `api/categories/${encodeURIComponent(id)}${reassignTo ? `?reassignTo=${encodeURIComponent(reassignTo)}` : ''}`);
export const addFeature = (categoryId, name) => request('POST', `api/categories/${encodeURIComponent(categoryId)}/features`, {name});
export const renameFeature = (categoryId, featureId, name) =>
    request('PUT', `api/categories/${encodeURIComponent(categoryId)}/features/${encodeURIComponent(featureId)}`, {name});
export const deleteFeature = (categoryId, featureId) =>
    request('DELETE', `api/categories/${encodeURIComponent(categoryId)}/features/${encodeURIComponent(featureId)}`);

export const searchComponents = parameters => request('GET', `api/components?${parameters}`);
export const fetchComponent = id => request('GET', `api/components/${encodeURIComponent(id)}`);
export const createComponent = component => request('POST', 'api/components', component);
export const updateComponent = (id, component) => request('PUT', `api/components/${encodeURIComponent(id)}`, component);
export const deleteComponent = id => request('DELETE', `api/components/${encodeURIComponent(id)}`);
export const mergeComponent = (id, intoId) =>
    request('POST', `api/components/${encodeURIComponent(id)}/merge?into=${encodeURIComponent(intoId)}`);
export const labelComponents = (ids, {add, remove}) => request('POST', 'api/components/labels', {ids, add, remove});
/** Every label in use with its part count, for pickers that offer existing labels. */
export const fetchLabels = async () => (await searchComponents('')).labelCounts;
