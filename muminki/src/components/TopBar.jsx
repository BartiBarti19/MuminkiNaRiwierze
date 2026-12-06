import PeopleCounter from "./PeopleCounter";
import "./TopBar.css"

function TopBar() {
    return (
        <header className="top-bar">
            <div>
                <h1 className="top-bar-title">Connectr</h1>
                <p className="top-bar-subtitle">See what's happening around you</p>
            </div>

            <div className="flex-1"/>
            <PeopleCounter />
        </header>
    )
}

export default TopBar;