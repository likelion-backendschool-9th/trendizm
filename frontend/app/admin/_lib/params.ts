/** 같은 이름을 여러 번 쓴 주소(?page=1&page=2)면 배열로 온다. 첫 번째 값을 쓴다 */
export const firstParam = (value: string | string[] | undefined) => (Array.isArray(value) ? value[0] : value);
