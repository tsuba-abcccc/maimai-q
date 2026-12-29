// When a missing Nginx location has just been fixed, a cache can still have the site's
// HTML at an API URL. Retry only reads, once, with a fresh URL and the same abort signal.
export async function fetchApiResponse(url, options, request = fetch) {
  let response = await request(url, options)
  const isPage = () => response.headers.get('content-type')?.toLowerCase().includes('text/html')
  if (response.ok && isPage() && (!options.method || options.method === 'GET')) {
    const fresh = new URL(url, window.location.href)
    fresh.searchParams.set('_refresh', String(Date.now()))
    response = await request(fresh, options)
  }
  if (isPage()) throw new Error('Expected an API response')
  return response
}
